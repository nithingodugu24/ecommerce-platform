package com.nithingodugu.ecommerce.paymentservice;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nithingodugu.ecommerce.paymentservice.exceptions.ProviderRejectedException;
import com.nithingodugu.ecommerce.paymentservice.exceptions.ServiceUnavailableException;
import com.nithingodugu.ecommerce.paymentservice.provider.StripeProvider;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;

class StripeProviderTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private String sign(String secret, long timestamp, String body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String hex = HexFormat.of().formatHex(
                mac.doFinal((timestamp + "." + body).getBytes(StandardCharsets.UTF_8))
        );
        return "t=" + timestamp + ",v1=" + hex;
    }

    @Test
    void verifiesRawBodyRejectsTamperExpiryAndLiveMode() throws Exception {
        StripeProvider provider = new StripeProvider(mapper, "sk_test_123", "whsec_test", "http://localhost:3000");
        String body = "{\"id\":\"evt_1\",\"livemode\":false}";
        long now = Instant.now().getEpochSecond();

        JsonNode verified = provider.verify(body, sign("whsec_test", now, body));
        assertEquals("evt_1", verified.path("id").asText());

        assertThrows(IllegalArgumentException.class, () ->
                provider.verify(body + " ", sign("whsec_test", now, body))
        );
        assertThrows(IllegalArgumentException.class, () ->
                provider.verify(body, sign("whsec_test", now - 600, body))
        );

        String liveBody = "{\"id\":\"evt_live\",\"livemode\":true}";
        assertThrows(IllegalArgumentException.class, () ->
                provider.verify(liveBody, sign("whsec_test", now, liveBody))
        );
    }

    @Test
    void handlesMultipleV1SignaturesIncludingMalformedEntryDuringKeyRotation() throws Exception {
        StripeProvider provider = new StripeProvider(mapper, "sk_test_123", "whsec_test", "http://localhost:3000");
        String body = "{\"id\":\"evt_rot\",\"livemode\":false}";
        long now = Instant.now().getEpochSecond();

        String validSig = sign("whsec_test", now, body);
        String rotatedHeader = "t=" + now + ",v1=not-hex-garbage," + validSig.substring(validSig.indexOf("v1="));
        JsonNode verified = provider.verify(body.getBytes(StandardCharsets.UTF_8), rotatedHeader);
        assertEquals("evt_rot", verified.path("id").asText());
    }

    @Test
    void enforcesTestKeyGuardAndDistinguishesPermanent4xxFromTransient5xx() throws Exception {
        StripeProvider liveKeyProvider = new StripeProvider(mapper, "sk_live_forbidden", "whsec_test", "http://localhost:3000");
        assertThrows(IllegalStateException.class, () -> liveKeyProvider.getRefund("re_123"));

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/refunds", exchange -> {
            byte[] resp = "{\"error\":{\"code\":\"charge_already_refunded\"}}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(400, resp.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(resp);
            }
        });
        server.createContext("/v1/checkout/sessions", exchange -> {
            byte[] resp = "{\"error\":{\"type\":\"api_error\"}}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(503, resp.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(resp);
            }
        });
        server.start();

        try {
            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
            StripeProvider provider = new StripeProvider(
                    mapper, "sk_test_123", "whsec_test", "http://localhost:3000", baseUrl, "inr"
            );

            assertThrows(ProviderRejectedException.class, () -> provider.refund("p1", "pi_123"));
            assertThrows(ServiceUnavailableException.class, () ->
                    provider.checkout("p1", "ORD-1", new java.math.BigDecimal("100.00"))
            );
        } finally {
            server.stop(0);
        }
    }
}
