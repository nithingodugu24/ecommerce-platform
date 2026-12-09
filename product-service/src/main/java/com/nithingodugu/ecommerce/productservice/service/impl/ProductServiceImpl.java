package com.nithingodugu.ecommerce.productservice.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nithingodugu.ecommerce.common.contract.product.ProductPriceDetail;
import com.nithingodugu.ecommerce.common.contract.product.ProductPricingItem;
import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingRequest;
import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingResponse;
import com.nithingodugu.ecommerce.common.contract.product.ProductsPricingStatus;
import com.nithingodugu.ecommerce.common.event.ProductCreatedEvent;
import com.nithingodugu.ecommerce.common.event.ProductDeletedEvent;
import com.nithingodugu.ecommerce.productservice.domain.entity.Product;
import com.nithingodugu.ecommerce.productservice.dto.CreateProductRequestDto;
import com.nithingodugu.ecommerce.productservice.dto.EditProductRequestDto;
import com.nithingodugu.ecommerce.productservice.dto.PageResponse;
import com.nithingodugu.ecommerce.productservice.dto.ProductResponseDto;
import com.nithingodugu.ecommerce.productservice.exceptions.ProductNotFoundException;
import com.nithingodugu.ecommerce.productservice.outbox.KafkaTopics;
import com.nithingodugu.ecommerce.productservice.outbox.entity.OutboxEvent;
import com.nithingodugu.ecommerce.productservice.outbox.entity.OutboxStatus;
import com.nithingodugu.ecommerce.productservice.outbox.repository.OutboxEventRepository;
import com.nithingodugu.ecommerce.productservice.repository.ProductRepository;
import com.nithingodugu.ecommerce.productservice.service.ProductService;
import com.nithingodugu.ecommerce.productservice.util.IdGenerator;
import io.opentelemetry.api.trace.Span;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static net.logstash.logback.argument.StructuredArguments.kv;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProductServiceImpl implements ProductService {

    private static final String PRODUCT_CACHE = "product";
    private static final String PRODUCT_PAGE_CACHE = "product_page";
    private static final String PRODUCT_SEARCH_CACHE = "product_search";
    private static final int MAX_QUOTE_QUANTITY = 10000;
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("id", "name", "price", "category", "createdAt");

    private final ProductRepository productRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final IdGenerator idGenerator;
    private final ObjectMapper objectMapper;

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = PRODUCT_PAGE_CACHE, allEntries = true),
            @CacheEvict(cacheNames = PRODUCT_SEARCH_CACHE, allEntries = true)
    })
    @Transactional
    public ProductResponseDto createProduct(CreateProductRequestDto request) {
        log.info("Create product attempt",
                kv("name", request.name()),
                kv("category", request.category()),
                kv("price", request.price())
        );

        String productId = idGenerator.generateProductId();

        Product product = Product.builder()
                .productId(productId)
                .name(request.name().trim())
                .description(request.description())
                .image(request.image())
                .price(request.price())
                .category(request.category().trim())
                .active(true)
                .build();

        productRepository.save(product);

        ProductCreatedEvent event = new ProductCreatedEvent(
                product.getProductId(),
                product.getName(),
                request.availableQuantity()
        );
        OutboxEvent outbox = saveOutboxEvent(productId, KafkaTopics.PRODUCT_CREATED, event);

        log.info("Product created successfully",
                kv("productId", productId),
                kv("eventId", outbox.getEventId()),
                kv("topic", KafkaTopics.PRODUCT_CREATED)
        );

        return mapToResponse(product);
    }

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = PRODUCT_CACHE, key = "#productId"),
            @CacheEvict(cacheNames = PRODUCT_PAGE_CACHE, allEntries = true),
            @CacheEvict(cacheNames = PRODUCT_SEARCH_CACHE, allEntries = true)
    })
    @Transactional
    public ProductResponseDto editProduct(String productId, EditProductRequestDto request) {
        log.info("Edit product attempt", kv("productId", productId));

        Product product = productRepository.findByProductId(productId)
                .orElseThrow(() -> {
                    log.warn("Edit product failed",
                            kv("reason", "PRODUCT_NOT_FOUND"),
                            kv("productId", productId));
                    return new ProductNotFoundException("Product not found");
                });

        if (!product.getActive()) {
            if (Boolean.TRUE.equals(request.active())) {
                throw new IllegalStateException("A deactivated product cannot be reactivated");
            }
            throw new IllegalStateException("A deactivated product cannot be modified");
        }

        boolean deactivating = Boolean.FALSE.equals(request.active());
        product.setName(request.name().trim());
        product.setDescription(request.description());
        product.setImage(request.image());
        product.setPrice(request.price());
        product.setCategory(request.category().trim());
        product.setActive(request.active());

        product = productRepository.save(product);

        if (deactivating) {
            saveOutboxEvent(productId, KafkaTopics.PRODUCT_DELETED, new ProductDeletedEvent(productId));
        }

        log.info("Edit product success",
                kv("productId", productId),
                kv("active", product.getActive())
        );

        return mapToResponse(product);
    }

    @Override
    @Cacheable(cacheNames = PRODUCT_CACHE, key = "#productId")
    @Transactional(readOnly = true)
    public ProductResponseDto getProductById(String productId) {
        log.debug("Get product attempt", kv("productId", productId));

        Product product = productRepository.findByProductId(productId)
                .filter(Product::getActive)
                .orElseThrow(() -> {
                    log.warn("Get product failed",
                            kv("reason", "PRODUCT_NOT_FOUND"),
                            kv("productId", productId));
                    return new ProductNotFoundException("Product not found");
                });

        return mapToResponse(product);
    }

    @Override
    @Caching(evict = {
            @CacheEvict(cacheNames = PRODUCT_CACHE, key = "#productId"),
            @CacheEvict(cacheNames = PRODUCT_PAGE_CACHE, allEntries = true),
            @CacheEvict(cacheNames = PRODUCT_SEARCH_CACHE, allEntries = true)
    })
    @Transactional
    public void deleteProduct(String productId) {
        log.info("Delete product attempt", kv("productId", productId));

        Product product = productRepository.findByProductId(productId)
                .orElseThrow(() -> {
                    log.warn("Delete product failed",
                            kv("reason", "PRODUCT_NOT_FOUND"),
                            kv("productId", productId));
                    return new ProductNotFoundException("Product not found");
                });

        if (!product.getActive()) {
            return;
        }

        product.setActive(false);
        productRepository.save(product);
        saveOutboxEvent(productId, KafkaTopics.PRODUCT_DELETED, new ProductDeletedEvent(productId));

        log.info("Delete product success", kv("productId", productId));
    }

    @Override
    @Transactional(readOnly = true)
    public ProductsPricingResponse quote(ProductsPricingRequest request) {
        if (request == null || request.items() == null || request.items().isEmpty() || request.items().size() > 100) {
            throw new IllegalArgumentException("Invalid pricing request");
        }

        Map<String, Integer> requestedQtyMap = new LinkedHashMap<>();
        for (ProductPricingItem item : request.items()) {
            if (item == null || item.productId() == null || item.productId().isBlank()
                    || item.quantity() == null || item.quantity() < 1 || item.quantity() > MAX_QUOTE_QUANTITY) {
                throw new IllegalArgumentException("Invalid pricing item");
            }
            requestedQtyMap.merge(item.productId().trim(), item.quantity(), (a, b) -> {
                long sum = (long) a + (long) b;
                if (sum > MAX_QUOTE_QUANTITY) {
                    throw new IllegalArgumentException("Quantity per product cannot exceed " + MAX_QUOTE_QUANTITY);
                }
                return (int) sum;
            });
        }

        log.info("Pricing quote attempt", kv("itemsCount", requestedQtyMap.size()));

        List<Product> products = productRepository.findByProductIdIn(requestedQtyMap.keySet());
        if (products.size() != requestedQtyMap.size()) {
            log.warn("Pricing quote failed",
                    kv("reason", "PRODUCTS_NOT_FOUND"),
                    kv("requestedCount", requestedQtyMap.size()),
                    kv("foundCount", products.size()));

            return new ProductsPricingResponse(
                    ProductsPricingStatus.INVALID_PRODUCT,
                    "One or more products not found",
                    null,
                    null
            );
        }

        List<ProductPriceDetail> priceDetails = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;

        for (Product product : products) {
            if (!product.getActive()) {
                log.warn("Pricing quote failed",
                        kv("reason", "PRODUCT_INACTIVE"),
                        kv("productId", product.getProductId()));
                return new ProductsPricingResponse(
                        ProductsPricingStatus.INVALID_PRODUCT,
                        "Product inactive: " + product.getProductId(),
                        null,
                        null
                );
            }

            int qty = requestedQtyMap.get(product.getProductId());
            BigDecimal lineTotal = product.getPrice().multiply(BigDecimal.valueOf(qty));
            total = total.add(lineTotal);

            priceDetails.add(new ProductPriceDetail(
                    product.getProductId(),
                    product.getName(),
                    qty,
                    product.getPrice(),
                    lineTotal
            ));
        }

        return new ProductsPricingResponse(
                ProductsPricingStatus.VERIFIED,
                "success",
                priceDetails,
                total
        );
    }

    @Override
    @Cacheable(
            cacheNames = PRODUCT_SEARCH_CACHE,
            key = "(#category == null ? '' : #category.trim().toLowerCase()) + '_' + (#name == null ? '' : #name.trim().toLowerCase()) + '_' + #pageable.pageNumber + '_' + #pageable.pageSize + '_' + #pageable.sort"
    )
    @Transactional(readOnly = true)
    public PageResponse<ProductResponseDto> findPublic(String category, String name, Pageable pageable) {
        validateSort(pageable);
        String cleanCategory = category == null ? "" : category.trim();
        String namePattern = buildLikePattern(name);
        return new PageResponse<>(
                productRepository.findPublic(cleanCategory, namePattern, pageable).map(this::mapToResponse)
        );
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ProductResponseDto> findAdmin(String category, String search, Boolean active, Pageable pageable) {
        validateSort(pageable);
        String cleanCategory = category == null ? "" : category.trim();
        String searchPattern = buildLikePattern(search);
        return new PageResponse<>(
                productRepository.findAdmin(cleanCategory, searchPattern, active, pageable).map(this::mapToResponse)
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

    private OutboxEvent saveOutboxEvent(String aggregateId, String topic, Object payloadObj) {
        String payload;
        try {
            payload = objectMapper.writeValueAsString(payloadObj);
        } catch (JsonProcessingException ex) {
            log.error("Product event serialization failed",
                    kv("productId", aggregateId),
                    kv("topic", topic),
                    kv("error", ex.getMessage()),
                    ex);
            throw new IllegalStateException("Failed to serialize product event", ex);
        }

        OutboxEvent outbox = new OutboxEvent();
        outbox.setEventId(UUID.randomUUID().toString());
        outbox.setAggregateType("Product");
        outbox.setAggregateId(aggregateId);
        outbox.setTopic(topic);
        outbox.setPayload(payload);
        outbox.setStatus(OutboxStatus.PENDING);
        outbox.setRequestId(MDC.get("requestId"));

        var currentSpan = Span.current().getSpanContext();
        if (currentSpan.isValid()) {
            outbox.setOriginalTraceId(currentSpan.getTraceId());
            outbox.setOriginalSpanId(currentSpan.getSpanId());
        }

        return outboxEventRepository.save(outbox);
    }

    private ProductResponseDto mapToResponse(Product product) {
        return new ProductResponseDto(
                product.getProductId(),
                product.getName(),
                product.getDescription(),
                product.getImage(),
                product.getPrice(),
                product.getCategory(),
                product.getActive(),
                product.getCreatedAt()
        );
    }
}
