package com.digiyak.finance.internal;

import com.digiyak.shared.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

/** Paystack collection adapter. API keys are used only in server-to-server requests. */
@Component("paystackMoMoGateway")
public class PaystackMoMoGateway implements PaymentGateway {

    private final RestClient restClient;
    private final String secretKey;
    private final String webhookSecret;

    public PaystackMoMoGateway(
            RestClient.Builder restClientBuilder,
            @Value("${digiyak.payment.paystack.base-url:https://api.paystack.co}") String baseUrl,
            @Value("${digiyak.payment.paystack.secret-key:}") String secretKey,
            @Value("${digiyak.payment.paystack.webhook-secret:}") String webhookSecret
    ) {
        this.restClient = restClientBuilder.baseUrl(baseUrl).build();
        this.secretKey = secretKey;
        this.webhookSecret = webhookSecret;
    }

    @Override
    public Initialization initialize(String reference, long amountPesewas, String customerEmail, UUID deliveryRequestId) {
        if (!isSecretConfigured(secretKey, "sk_test_replace_me")) {
            throw providerNotConfigured();
        }
        try {
            JsonNode response = restClient.post()
                    .uri("/transaction/initialize")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("Authorization", "Bearer " + secretKey)
                    .body(Map.of(
                            "email", customerEmail,
                            "amount", amountPesewas,
                            "currency", "GHS",
                            "reference", reference,
                            "metadata", Map.of("delivery_request_id", deliveryRequestId.toString())
                    ))
                    .retrieve()
                    .body(JsonNode.class);
            JsonNode data = response != null ? response.path("data") : null;
            String gatewayReference = data != null ? data.path("reference").asString(reference) : reference;
            String checkoutUrl = data != null ? data.path("authorization_url").asString(null) : null;
            if (checkoutUrl == null || checkoutUrl.isBlank()) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "PAYMENT_PROVIDER_ERROR",
                        "Paystack did not return a checkout URL");
            }
            return new Initialization(gatewayReference, checkoutUrl);
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "PAYMENT_PROVIDER_UNAVAILABLE",
                    "Paystack could not initialize the payment");
        }
    }

    @Override
    public Verification verify(String reference) {
        if (!isSecretConfigured(secretKey, "sk_test_replace_me")) {
            throw providerNotConfigured();
        }
        try {
            JsonNode response = restClient.get()
                    .uri("/transaction/verify/{reference}", reference)
                    .header("Authorization", "Bearer " + secretKey)
                    .retrieve()
                    .body(JsonNode.class);
            JsonNode data = response != null ? response.path("data") : null;
            if (data == null || data.isMissingNode()) {
                return new Verification(false, 0, "GHS", reference);
            }
            return new Verification(
                    "success".equalsIgnoreCase(data.path("status").asString("")),
                    data.path("amount").asLong(0),
                    data.path("currency").asString(""),
                    data.path("reference").asString(reference)
            );
        } catch (RestClientException ex) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "PAYMENT_PROVIDER_UNAVAILABLE",
                    "Paystack could not verify the payment");
        }
    }

    @Override
    public boolean verifyWebhookSignature(String signature, String payload) {
        if (!isSecretConfigured(webhookSecret, "whsec_replace_me") || signature == null || payload == null) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            byte[] expected = HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)))
                    .getBytes(StandardCharsets.US_ASCII);
            byte[] received = signature.trim().toLowerCase().getBytes(StandardCharsets.US_ASCII);
            return MessageDigest.isEqual(expected, received);
        } catch (java.security.GeneralSecurityException ex) {
            throw new IllegalStateException("HMAC-SHA512 is unavailable", ex);
        }
    }

    private ApiException providerNotConfigured() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_PROVIDER_NOT_CONFIGURED",
                "Paystack payment processing is not configured");
    }

    private boolean isSecretConfigured(String secret, String placeholder) {
        return secret != null && !secret.isBlank() && !placeholder.equals(secret);
    }
}
