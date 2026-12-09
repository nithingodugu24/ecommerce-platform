package com.nithingodugu.ecommerce.inventoryservice.service.impl;

import com.nithingodugu.ecommerce.common.contract.inventory.InventoryReservationItem;
import com.nithingodugu.ecommerce.common.contract.inventory.InventoryReservationRequest;
import com.nithingodugu.ecommerce.common.contract.inventory.InventoryReservationResponse;
import com.nithingodugu.ecommerce.common.contract.inventory.InventoryReservationResult;
import com.nithingodugu.ecommerce.common.event.OrderCancelledEvent;
import com.nithingodugu.ecommerce.common.event.ProductCreatedEvent;
import com.nithingodugu.ecommerce.common.event.ProductDeletedEvent;
import com.nithingodugu.ecommerce.inventoryservice.config.TransactionLocks;
import com.nithingodugu.ecommerce.inventoryservice.domain.entity.Inventory;
import com.nithingodugu.ecommerce.inventoryservice.domain.entity.InventoryReservation;
import com.nithingodugu.ecommerce.inventoryservice.domain.entity.ReservationItem;
import com.nithingodugu.ecommerce.inventoryservice.domain.enums.InventoryStatus;
import com.nithingodugu.ecommerce.inventoryservice.domain.enums.ReservationStatus;
import com.nithingodugu.ecommerce.inventoryservice.dto.InventoryResponseDto;
import com.nithingodugu.ecommerce.inventoryservice.dto.InventorySummaryResponseDto;
import com.nithingodugu.ecommerce.inventoryservice.dto.InventoryUpdateRequestDto;
import com.nithingodugu.ecommerce.inventoryservice.exceptions.InventoryNotFoundException;
import com.nithingodugu.ecommerce.inventoryservice.exceptions.ReservationNotFoundException;
import com.nithingodugu.ecommerce.inventoryservice.repository.InventoryRepository;
import com.nithingodugu.ecommerce.inventoryservice.repository.InventoryReservationRepository;
import com.nithingodugu.ecommerce.inventoryservice.service.InventoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import static net.logstash.logback.argument.StructuredArguments.kv;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class InventoryServiceImpl implements InventoryService {

    private static final int MAX_ITEM_QUANTITY = 10000;
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("id", "productId", "availableQuantity", "reservedQuantity", "status");

    private final InventoryRepository inventoryRepository;
    private final InventoryReservationRepository inventoryReservationRepository;
    private final TransactionLocks locks;

    @Override
    public InventoryReservationResponse reservation(InventoryReservationRequest request) {
        if (request == null || request.orderId() == null || request.orderId().isBlank()
                || request.items() == null || request.items().isEmpty() || request.items().size() > 100) {
            throw new IllegalArgumentException("Invalid reservation request");
        }

        Map<String, Integer> quantities = new TreeMap<>();
        for (InventoryReservationItem item : request.items()) {
            if (item == null || item.productId() == null || item.productId().isBlank()
                    || item.quantity() == null || item.quantity() < 1 || item.quantity() > MAX_ITEM_QUANTITY) {
                throw new IllegalArgumentException("Invalid reservation item");
            }
            quantities.merge(item.productId().trim(), item.quantity(), (a, b) -> {
                long sum = (long) a + (long) b;
                if (sum > MAX_ITEM_QUANTITY) {
                    throw new IllegalArgumentException("Reservation quantity cannot exceed " + MAX_ITEM_QUANTITY);
                }
                return (int) sum;
            });
        }

        locks.lock("reservation:" + request.orderId());
        Optional<InventoryReservation> previous = inventoryReservationRepository.findByOrderId(request.orderId());
        if (previous.isPresent()) {
            InventoryReservation existing = previous.get();
            if (existing.getStatus() != ReservationStatus.RESERVED
                    && existing.getStatus() != ReservationStatus.COMMITTED) {
                throw new IllegalStateException("Reservation is closed");
            }
            Map<String, Integer> stored = new TreeMap<>();
            existing.getItems().forEach(i -> stored.put(i.getProductId(), i.getQuantity()));
            if (!stored.equals(quantities)) {
                throw new IllegalStateException("Reservation key reused for different items");
            }
            return new InventoryReservationResponse(InventoryReservationResult.SUCCESS, "Already reserved");
        }

        InventoryReservation reservation = new InventoryReservation();
        for (Map.Entry<String, Integer> item : quantities.entrySet()) {
            if (inventoryRepository.reserveStock(item.getKey(), item.getValue()) != 1) {
                log.warn("Stock reservation failed",
                        kv("orderId", request.orderId()),
                        kv("productId", item.getKey()),
                        kv("quantity", item.getValue()));
                throw new IllegalStateException("Insufficient stock for " + item.getKey());
            }
            reservation.addItem(item.getKey(), item.getValue());
        }

        reservation.setOrderId(request.orderId());
        reservation.setStatus(ReservationStatus.RESERVED);
        reservation.setExpiresAt(LocalDateTime.now().plusMinutes(30));
        inventoryReservationRepository.save(reservation);

        log.info("Inventory reserved",
                kv("orderId", request.orderId()),
                kv("itemCount", quantities.size()));

        return new InventoryReservationResponse(InventoryReservationResult.SUCCESS, "Reserved");
    }

    @Override
    public void handleProductCreated(ProductCreatedEvent event) {
        if (event == null || event.getProductId() == null || event.getProductId().isBlank()) {
            throw new IllegalArgumentException("Invalid product created event");
        }
        int initialQuantity = event.getInitialQuantity() == null ? 0 : event.getInitialQuantity();
        if (initialQuantity < 0) {
            throw new IllegalArgumentException("Negative stock is not allowed");
        }

        locks.lock("product:" + event.getProductId());
        if (inventoryRepository.existsByProductId(event.getProductId())) {
            return;
        }

        Inventory inventory = new Inventory();
        inventory.setProductId(event.getProductId());
        inventory.setAvailableQuantity(initialQuantity);
        inventoryRepository.save(inventory);

        log.info("Inventory initialized for product",
                kv("productId", event.getProductId()),
                kv("initialQuantity", initialQuantity));
    }

    @Override
    public void handleProductDeleted(ProductDeletedEvent event) {
        if (event == null || event.getProductId() == null || event.getProductId().isBlank()) {
            throw new IllegalArgumentException("Invalid product deleted event");
        }
        locks.lock("product:" + event.getProductId());
        inventoryRepository.findForUpdate(event.getProductId())
                .ifPresent(inv -> {
                    inv.setStatus(InventoryStatus.INACTIVE);
                    log.info("Inventory marked inactive", kv("productId", event.getProductId()));
                });
    }

    @Override
    public void processOrderCancelled(OrderCancelledEvent event) {
        if (event == null || event.getOrderId() == null || event.getOrderId().isBlank()) {
            throw new IllegalArgumentException("Invalid order cancelled event");
        }
        locks.lock("reservation:" + event.getOrderId());

        InventoryReservation reservation = inventoryReservationRepository
                .findByOrderId(event.getOrderId())
                .orElse(null);

        if (reservation == null) {
            // Tombstone prevents a delayed reserve from resurrecting a cancelled order.
            InventoryReservation tombstone = new InventoryReservation();
            tombstone.setOrderId(event.getOrderId());
            tombstone.setExpiresAt(LocalDateTime.now());
            tombstone.setStatus(ReservationStatus.RELEASED);
            inventoryReservationRepository.save(tombstone);
            log.info("Stored cancellation tombstone", kv("orderId", event.getOrderId()));
            return;
        }

        if (reservation.getStatus() == ReservationStatus.RELEASED
                || reservation.getStatus() == ReservationStatus.EXPIRED) {
            return;
        }

        boolean sold = reservation.getStatus() == ReservationStatus.COMMITTED;
        List<ReservationItem> items = new ArrayList<>(reservation.getItems());
        items.sort(Comparator.comparing(ReservationItem::getProductId));

        for (ReservationItem item : items) {
            int updated = sold
                    ? inventoryRepository.returnSoldStock(item.getProductId(), item.getQuantity())
                    : inventoryRepository.releaseStock(item.getProductId(), item.getQuantity());
            if (updated != 1) {
                throw new IllegalStateException("Stock release failed for " + item.getProductId());
            }
        }

        reservation.setStatus(ReservationStatus.RELEASED);
        inventoryReservationRepository.save(reservation);

        log.info("Inventory reservation released",
                kv("orderId", event.getOrderId()),
                kv("wasCommitted", sold));
    }

    @Override
    public void confirm(String orderId) {
        locks.lock("reservation:" + orderId);
        InventoryReservation reservation = inventoryReservationRepository.findByOrderId(orderId)
                .orElseThrow(() -> new ReservationNotFoundException("Reservation not found for order " + orderId));

        if (reservation.getStatus() == ReservationStatus.COMMITTED) {
            return;
        }
        if (reservation.getStatus() != ReservationStatus.RESERVED) {
            log.warn("Ignoring confirmation for closed reservation",
                    kv("orderId", orderId),
                    kv("status", reservation.getStatus()));
            return;
        }

        List<ReservationItem> items = new ArrayList<>(reservation.getItems());
        items.sort(Comparator.comparing(ReservationItem::getProductId));
        for (ReservationItem item : items) {
            if (inventoryRepository.consumeStock(item.getProductId(), item.getQuantity()) != 1) {
                throw new IllegalStateException("Stock confirmation failed for " + item.getProductId());
            }
        }

        reservation.setStatus(ReservationStatus.COMMITTED);
        inventoryReservationRepository.save(reservation);

        log.info("Inventory reservation committed", kv("orderId", orderId));
    }

    @Override
    public void expireReservation(String orderId) {
        locks.lock("reservation:" + orderId);
        InventoryReservation reservation = inventoryReservationRepository.findByOrderId(orderId)
                .orElse(null);

        if (reservation == null || reservation.getStatus() != ReservationStatus.RESERVED) {
            return;
        }
        if (reservation.getExpiresAt().isAfter(LocalDateTime.now())) {
            return;
        }

        List<ReservationItem> items = new ArrayList<>(reservation.getItems());
        items.sort(Comparator.comparing(ReservationItem::getProductId));
        for (ReservationItem item : items) {
            if (inventoryRepository.releaseStock(item.getProductId(), item.getQuantity()) != 1) {
                throw new IllegalStateException("Stock expiry release failed for " + item.getProductId());
            }
        }

        reservation.setStatus(ReservationStatus.EXPIRED);
        inventoryReservationRepository.save(reservation);

        log.info("Expired stale inventory reservation", kv("orderId", orderId));
    }

    @Override
    @Transactional(readOnly = true)
    public InventoryResponseDto getInventory(String productId) {
        Inventory inventory = inventoryRepository.findAnyByProductId(productId)
                .orElseThrow(() -> new InventoryNotFoundException("Inventory not found for product " + productId));
        return response(inventory);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<InventoryResponseDto> getAllInventory(
            String search,
            InventoryStatus status,
            boolean lowStockOnly,
            int lowStockThreshold,
            Pageable pageable
    ) {
        validateSort(pageable);
        int threshold = Math.max(0, lowStockThreshold);
        String pattern = buildLikePattern(search);
        return inventoryRepository.findAdminInventory(pattern, status, lowStockOnly, threshold, pageable)
                .map(this::response);
    }

    @Override
    @Transactional(readOnly = true)
    public InventorySummaryResponseDto getInventorySummary(int lowStockThreshold) {
        int threshold = Math.max(0, lowStockThreshold);
        long activeSkus = inventoryRepository.countByStatus(InventoryStatus.ACTIVE);
        long inactiveSkus = inventoryRepository.countByStatus(InventoryStatus.INACTIVE);
        long outOfStockCount = inventoryRepository.countByStatusAndAvailableQuantity(InventoryStatus.ACTIVE, 0);
        long lowStockCount = threshold == 0
                ? 0
                : inventoryRepository.countByStatusAndAvailableQuantityGreaterThanAndAvailableQuantityLessThanEqual(
                        InventoryStatus.ACTIVE, 0, threshold);
        long totalAvailableUnits = inventoryRepository.sumActiveAvailableQuantity();
        long totalReservedUnits = inventoryRepository.sumActiveReservedQuantity();
        return new InventorySummaryResponseDto(
                activeSkus + inactiveSkus,
                activeSkus,
                inactiveSkus,
                outOfStockCount,
                lowStockCount,
                totalAvailableUnits,
                totalReservedUnits
        );
    }

    @Override
    public InventoryResponseDto updateInventory(String productId, InventoryUpdateRequestDto request) {
        if (request == null || request.availableQuantity() == null || request.availableQuantity() < 0) {
            throw new IllegalArgumentException("Available quantity must be zero or positive");
        }
        Inventory inventory = inventoryRepository.findForUpdate(productId)
                .orElseThrow(() -> new InventoryNotFoundException("Inventory not found for product " + productId));
        inventory.setAvailableQuantity(request.availableQuantity());
        inventoryRepository.save(inventory);
        log.info("Inventory updated",
                kv("productId", productId),
                kv("availableQuantity", request.availableQuantity()));
        return response(inventory);
    }

    private InventoryResponseDto response(Inventory inventory) {
        return new InventoryResponseDto(
                inventory.getProductId(),
                inventory.getAvailableQuantity(),
                inventory.getReservedQuantity(),
                inventory.getStatus()
        );
    }

    private void validateSort(Pageable pageable) {
        pageable.getSort().forEach(order -> {
            if (!ALLOWED_SORT_FIELDS.contains(order.getProperty())) {
                throw new IllegalArgumentException("Unsupported sort field: " + order.getProperty());
            }
        });
    }

    private String buildLikePattern(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String escaped = raw.trim()
                .toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
