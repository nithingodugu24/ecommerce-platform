package com.nithingodugu.ecommerce.cartservice.service.impl;

import com.nithingodugu.ecommerce.cartservice.config.TransactionLocks;
import com.nithingodugu.ecommerce.cartservice.contract.CreateOrderRequest;
import com.nithingodugu.ecommerce.cartservice.contract.OrderItemRequest;
import com.nithingodugu.ecommerce.cartservice.contract.OrderResponse;
import com.nithingodugu.ecommerce.cartservice.domain.entity.Cart;
import com.nithingodugu.ecommerce.cartservice.domain.entity.CartItem;
import com.nithingodugu.ecommerce.cartservice.dto.AddToCartRequest;
import com.nithingodugu.ecommerce.cartservice.dto.CartItemRequest;
import com.nithingodugu.ecommerce.cartservice.dto.CartItemResponse;
import com.nithingodugu.ecommerce.cartservice.dto.CartResponse;
import com.nithingodugu.ecommerce.cartservice.exceptions.CartNotFoundException;
import com.nithingodugu.ecommerce.cartservice.exceptions.ItemNotFoundException;
import com.nithingodugu.ecommerce.cartservice.exceptions.ServiceUnavailableException;
import com.nithingodugu.ecommerce.cartservice.repository.CartRepository;
import com.nithingodugu.ecommerce.cartservice.service.CartService;
import com.nithingodugu.ecommerce.common.contract.product.ProductPriceDetail;
import com.nithingodugu.ecommerce.common.contract.product.ProductPricingItem;
import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingRequest;
import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingResponse;
import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingStatus;
import com.nithingodugu.ecommerce.common.exceptions.InvalidProductException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static net.logstash.logback.argument.StructuredArguments.kv;

@RequiredArgsConstructor
@Slf4j
@Service
public class CartServiceImpl implements CartService {

    private static final int MAX_ITEM_QUANTITY = 10000;

    private final CartRepository cartRepository;
    private final TransactionLocks locks;
    private final RemoteOperations remote;
    private final TransactionTemplate transactions;

    @Override
    @Transactional(readOnly = true)
    public CartResponse getCart(String userId) {
        Cart cart = cartRepository.findByUserId(userId).orElse(null);
        return mapToResponse(cart);
    }

    @Override
    public CartResponse addToCart(String userId, AddToCartRequest request) {
        log.info("AddToCart request",
                kv("userId", userId),
                kv("itemsCount", request.items().size())
        );

        Map<String, Integer> normalizedItems = normalizeIncomingItems(request.items());

        long startPricingRequest = System.currentTimeMillis();
        ProductsPricingResponse pricing = remote.getPricing(
                new ProductsPricingRequest(
                        normalizedItems.entrySet().stream()
                                .map(entry -> new ProductPricingItem(entry.getKey(), entry.getValue()))
                                .toList()
                )
        );

        log.info("Pricing response received",
                kv("status", pricing.status().name()),
                kv("message", pricing.message()),
                kv("durationMs", System.currentTimeMillis() - startPricingRequest)
        );

        guardPricingStatus(pricing);
        Map<String, BigDecimal> priceMap = buildPriceMap(pricing);

        return transactions.execute(status -> {
            locks.lock("cart:" + userId);

            Cart cart = cartRepository.findByUserId(userId)
                    .orElseGet(() -> {
                        Cart c = new Cart();
                        c.setUserId(userId);
                        c.setItems(new ArrayList<>());
                        return c;
                    });

            Map<String, CartItem> existing = cart.getItems().stream()
                    .collect(Collectors.toMap(CartItem::getProductId, i -> i));

            for (Map.Entry<String, Integer> entry : normalizedItems.entrySet()) {
                String productId = entry.getKey();
                int incomingQty = entry.getValue();
                BigDecimal unitPrice = requirePrice(priceMap, productId);

                if (existing.containsKey(productId)) {
                    CartItem item = existing.get(productId);
                    int updatedQty = addQuantityChecked(item.getQuantity(), incomingQty);
                    item.setQuantity(updatedQty);
                    item.setPriceSnapshot(unitPrice);
                } else {
                    CartItem item = new CartItem();
                    item.setProductId(productId);
                    item.setQuantity(incomingQty);
                    item.setPriceSnapshot(unitPrice);
                    cart.addItem(item);
                    existing.put(productId, item);
                }
            }

            Cart saved = cartRepository.save(touch(cart));
            log.info("Cart saved after addToCart",
                    kv("userId", userId),
                    kv("totalItems", saved.getItems().size())
            );
            return mapToResponse(saved);
        });
    }

    @Override
    public CartResponse updateItemQuantity(String userId, String productId, int quantity) {
        log.info("UpdateItemQuantity request",
                kv("userId", userId),
                kv("productId", productId),
                kv("quantity", quantity)
        );

        if (quantity < 0 || quantity > MAX_ITEM_QUANTITY) {
            throw new IllegalArgumentException("Quantity must be between 0 and " + MAX_ITEM_QUANTITY);
        }

        BigDecimal verifiedPrice = null;
        if (quantity > 0) {
            ProductsPricingResponse pricing = remote.getPricing(
                    new ProductsPricingRequest(List.of(new ProductPricingItem(productId, quantity)))
            );
            guardPricingStatus(pricing);
            verifiedPrice = requirePrice(buildPriceMap(pricing), productId);
        }

        BigDecimal finalPrice = verifiedPrice;
        return transactions.execute(status -> {
            locks.lock("cart:" + userId);

            if (quantity == 0) {
                Cart existingCart = cartRepository.findByUserId(userId).orElse(null);
                if (existingCart == null) {
                    return mapToResponse(null);
                }
                existingCart.getItems().removeIf(i -> i.getProductId().equals(productId));
                log.info("Item removed via zero quantity",
                        kv("userId", userId),
                        kv("productId", productId)
                );
                return mapToResponse(cartRepository.save(touch(existingCart)));
            }

            Cart cart = cartRepository.findByUserId(userId)
                    .orElseGet(() -> {
                        Cart c = new Cart();
                        c.setUserId(userId);
                        c.setItems(new ArrayList<>());
                        return c;
                    });

            CartItem item = cart.getItems().stream()
                    .filter(i -> i.getProductId().equals(productId))
                    .findFirst()
                    .orElseGet(() -> {
                        CartItem created = new CartItem();
                        created.setProductId(productId);
                        cart.addItem(created);
                        return created;
                    });

            item.setQuantity(quantity);
            item.setPriceSnapshot(finalPrice);

            return mapToResponse(cartRepository.save(touch(cart)));
        });
    }

    @Override
    @Transactional
    public CartResponse removeItem(String userId, String productId) {
        locks.lock("cart:" + userId);

        log.info("RemoveItem request",
                kv("userId", userId),
                kv("productId", productId)
        );

        Cart cart = requireCart(userId);
        boolean removed = cart.getItems().removeIf(i -> i.getProductId().equals(productId));
        if (!removed) {
            throw new ItemNotFoundException("Product %s not found in cart".formatted(productId));
        }

        log.info("Item removed from cart",
                kv("userId", userId),
                kv("productId", productId)
        );
        return mapToResponse(cartRepository.save(touch(cart)));
    }

    @Override
    @Transactional
    public void clearCart(String userId) {
        locks.lock("cart:" + userId);
        log.info("ClearCart request", kv("userId", userId));

        cartRepository.findByUserId(userId).ifPresent(cart -> {
            cart.getItems().clear();
            cartRepository.save(touch(cart));
            log.info("Cart cleared", kv("userId", userId));
        });
    }

    @Override
    public OrderResponse checkout(String userId) {
        log.info("Checkout request", kv("userId", userId));

        CreateOrderRequest orderRequest = transactions.execute(status -> {
            locks.lock("cart:" + userId);
            Cart cart = requireCart(userId);
            if (cart.getItems().isEmpty()) {
                throw new IllegalStateException("Cannot checkout an empty cart");
            }

            List<OrderItemRequest> items = cart.getItems().stream()
                    .map(i -> new OrderItemRequest(i.getProductId(), i.getQuantity()))
                    .toList();
            long version = cart.getVersion() == null ? 0L : cart.getVersion();
            return new CreateOrderRequest(items, "cart:" + cart.getId() + ":" + version);
        });

        OrderResponse orderResponse = remote.createOrderClient(orderRequest);

        transactions.executeWithoutResult(status -> {
            locks.lock("cart:" + userId);
            cartRepository.findByUserId(userId).ifPresent(cart -> {
                cart.getItems().clear();
                cartRepository.save(touch(cart));
            });
        });

        log.info("Order created and cart cleared",
                kv("userId", userId),
                kv("orderId", orderResponse.orderId())
        );

        return orderResponse;
    }

    private Map<String, Integer> normalizeIncomingItems(List<CartItemRequest> items) {
        Map<String, Integer> merged = new TreeMap<>();
        for (CartItemRequest item : items) {
            merged.merge(item.productId().trim(), item.quantity(), this::addQuantityChecked);
        }
        return new LinkedHashMap<>(merged);
    }

    private int addQuantityChecked(int current, int added) {
        long sum = (long) current + (long) added;
        if (sum > MAX_ITEM_QUANTITY) {
            throw new IllegalArgumentException("Item quantity cannot exceed " + MAX_ITEM_QUANTITY);
        }
        return (int) sum;
    }

    private Map<String, BigDecimal> buildPriceMap(ProductsPricingResponse pricing) {
        if (pricing.items() == null) {
            return Map.of();
        }
        return pricing.items().stream()
                .collect(Collectors.toMap(
                        ProductPriceDetail::productId,
                        ProductPriceDetail::unitPrice,
                        (first, second) -> first
                ));
    }

    private BigDecimal requirePrice(Map<String, BigDecimal> priceMap, String productId) {
        BigDecimal price = priceMap.get(productId);
        if (price == null || price.signum() <= 0) {
            throw new InvalidProductException("Valid price unavailable for product " + productId);
        }
        return price.setScale(2, RoundingMode.HALF_UP);
    }

    private Cart touch(Cart cart) {
        cart.setUpdatedAt(LocalDateTime.now());
        return cart;
    }

    private Cart requireCart(String userId) {
        return cartRepository.findByUserId(userId)
                .orElseThrow(() -> new CartNotFoundException("No cart found for user " + userId));
    }

    private void guardPricingStatus(ProductsPricingResponse pricing) {
        if (pricing == null || pricing.status() == ProductsPricingStatus.FAILED) {
            throw new ServiceUnavailableException(
                    pricing == null ? "Product service unavailable" : pricing.message()
            );
        }
        if (pricing.status() == ProductsPricingStatus.INVALID_PRODUCT) {
            log.warn("Pricing guard: invalid product", kv("message", pricing.message()));
            throw new InvalidProductException(pricing.message());
        }
    }

    private CartResponse mapToResponse(Cart cart) {
        if (cart == null || cart.getItems() == null) {
            return new CartResponse(List.of(), BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        }

        List<CartItemResponse> items = cart.getItems().stream()
                .map(item -> new CartItemResponse(
                        item.getProductId(),
                        item.getQuantity(),
                        item.getPriceSnapshot()
                ))
                .toList();

        BigDecimal subtotal = items.stream()
                .map(item -> item.price().multiply(BigDecimal.valueOf(item.quantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        return new CartResponse(items, subtotal);
    }
}
