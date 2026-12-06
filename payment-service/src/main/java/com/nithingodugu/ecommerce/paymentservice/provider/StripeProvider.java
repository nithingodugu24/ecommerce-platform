package com.nithingodugu.ecommerce.paymentservice.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nithingodugu.ecommerce.paymentservice.exceptions.ProviderRejectedException;
import com.nithingodugu.ecommerce.paymentservice.exceptions.ServiceUnavailableException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import static net.logstash.logback.argument.StructuredArguments.kv;

@Slf4j
@Component
public class StripeProvider {

    private static final String DEFAULT_API_BASE = "https://api.stripe.com/v1";

    private final ObjectMapper mapper;
    private final String key;
    private final String webhookSecret;
    private final String site;
    private final String apiBaseUrl;
    private final String currency;
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public StripeProvider(
            ObjectMapper mapper,
            String key,
            String webhookSecret,
            String site
    ) {
        this(mapper, key, webhookSecret, site, DEFAULT_API_BASE, "inr");
    }

    @Autowired
    public StripeProvider(
            ObjectMapper mapper,
            @Value("${stripe.secret-key:}") String key,
            @Value("${stripe.webhook-secret:}") String webhookSecret,
            @Value("${app.site-url:http://localhost:3000}") String site,
            @Value("${stripe.api-base-url:https://api.stripe.com/v1}") String apiBaseUrl,
            @Value("${stripe.currency:inr}") String currency
    ) {
        this.mapper = mapper;
        this.key = key == null ? "" : key.trim();
        this.webhookSecret = webhookSecret == null ? "" : webhookSecret.trim();
        this.site = site == null ? "http://localhost:3000" : site.trim().replaceAll("/$", "");
        this.apiBaseUrl = (apiBaseUrl == null || apiBaseUrl.isBlank() ? DEFAULT_API_BASE : apiBaseUrl.trim())
                .replaceAll("/$", "");
        this.currency = (currency == null || currency.isBlank() ? "inr" : currency.trim().toLowerCase(Locale.ROOT));
    }

    public String getCurrency() {
        return currency;
    }

    public JsonNode checkout(String paymentId, String orderId, BigDecimal amount) {
        Map<String, String> data = new LinkedHashMap<>();
        data.put("mode", "payment");
        data.put("success_url", site + "/?payment=returned");
        data.put("cancel_url", site + "/?payment=cancelled");
        data.put("expires_at", Long.toString(Instant.now().plusSeconds(1800).getEpochSecond()));
        data.put("client_reference_id", paymentId);
        data.put("metadata[paymentId]", paymentId);
        data.put("line_items[0][price_data][currency]", currency);
        data.put("line_items[0][price_data][unit_amount]", Long.toString(amount.movePointRight(2).longValueExact()));
        data.put("line_items[0][price_data][product_data][name]", "Order " + orderId);
        data.put("line_items[0][quantity]", "1");
        return post("checkout/sessions", data, "checkout-" + paymentId);
    }

    public JsonNode getRefund(String refundId) {
        ensureTestModeKey();
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(apiBaseUrl + "/refunds/" + encode(refundId)))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + key)
                    .GET()
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            return parseProviderResponse("refunds/" + refundId, response);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ServiceUnavailableException("Refund lookup interrupted");
        } catch (IOException ex) {
            throw new ServiceUnavailableException("Payment provider unavailable during refund lookup");
        }
    }

    public JsonNode refund(String idempotencySuffix, String paymentIntent) {
        if (paymentIntent == null || paymentIntent.isBlank()) {
            throw new ProviderRejectedException("Missing provider payment reference for refund");
        }
        return post("refunds", Map.of("payment_intent", paymentIntent), "refund-" + idempotencySuffix);
    }

    private JsonNode post(String path, Map<String, String> data, String idempotencyKey) {
        ensureTestModeKey();
        String body = data.entrySet().stream()
                .map(entry -> encode(entry.getKey()) + "=" + encode(entry.getValue()))
                .collect(Collectors.joining("&"));
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(apiBaseUrl + "/" + path))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + key)
                    .header("Idempotency-Key", idempotencyKey)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            return parseProviderResponse(path, response);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ServiceUnavailableException("Payment provider request interrupted");
        } catch (IOException ex) {
            throw new ServiceUnavailableException("Payment provider unavailable");
        }
    }

    private JsonNode parseProviderResponse(String path, HttpResponse<String> response) throws IOException {
        int status = response.statusCode();
        if (status >= 200 && status < 300) {
            return mapper.readTree(response.body());
        }

        String providerCode = extractProviderErrorCode(response.body());
        log.warn("Stripe API returned non-2xx response",
                kv("path", path),
                kv("status", status),
                kv("providerCode", providerCode));

        if (status >= 400 && status < 500 && status != 429) {
            throw new ProviderRejectedException("Payment provider rejected request (" + providerCode + ")");
        }
        throw new ServiceUnavailableException("Payment provider temporarily unavailable");
    }

    private String extractProviderErrorCode(String body) {
        try {
            JsonNode err = mapper.readTree(body).path("error");
            String code = err.path("code").asText("");
            if (!code.isBlank()) {
                return code;
            }
            String type = err.path("type").asText("");
            return type.isBlank() ? "provider_error" : type;
        } catch (Exception ignored) {
            return "provider_error";
        }
    }

    private void ensureTestModeKey() {
        if (!key.startsWith("sk_test_")) {
            throw new IllegalStateException("Configure a Stripe test secret key");
        }
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    public JsonNode verify(String body, String signature) {
        if (body == null) {
            throw new IllegalArgumentException("Missing webhook payload");
        }
        return verify(body.getBytes(StandardCharsets.UTF_8), signature);
    }

    public JsonNode verify(byte[] rawBody, String signature) {
        if (webhookSecret.isBlank() || signature == null || signature.isBlank() || rawBody == null) {
            throw new IllegalArgumentException("Missing webhook signature configuration");
        }
        try {
            String timestamp = null;
            List<String> signatures = new ArrayList<>();
            for (String part : signature.split(",")) {
                String[] pair = part.trim().split("=", 2);
                if (pair.length != 2) {
                    continue;
                }
                if ("t".equals(pair[0])) {
                    timestamp = pair[1];
                } else if ("v1".equals(pair[0])) {
                    signatures.add(pair[1]);
                }
            }

            if (timestamp == null || Math.abs(Instant.now().getEpochSecond() - Long.parseLong(timestamp)) > 300) {
                throw new IllegalArgumentException("Expired webhook");
            }

            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update((timestamp + ".").getBytes(StandardCharsets.UTF_8));
            byte[] expected = mac.doFinal(rawBody);

            boolean valid = false;
            HexFormat hex = HexFormat.of();
            for (String candidate : signatures) {
                try {
                    byte[] decoded = hex.parseHex(candidate);
                    if (MessageDigest.isEqual(expected, decoded)) {
                        valid = true;
                        break;
                    }
                } catch (IllegalArgumentException ignored) {
                    // Skip malformed candidate and continue checking remaining v1 entries during key rotation.
                }
            }

            if (!valid) {
                throw new IllegalArgumentException("Invalid webhook signature");
            }

            JsonNode event = mapper.readTree(rawBody);
            if (event.path("id").asText().isBlank()) {
                throw new IllegalArgumentException("Missing event id");
            }
            if (event.path("livemode").asBoolean()) {
                throw new IllegalArgumentException("Live payments are disabled");
            }
            return event;
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid webhook", ex);
        }
    }
}
