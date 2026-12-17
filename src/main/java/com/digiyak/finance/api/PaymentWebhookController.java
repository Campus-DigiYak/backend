package com.digiyak.finance.api;

import com.digiyak.finance.internal.PaymentGatewayRouter;
import com.digiyak.finance.internal.PaymentIntentService;
import com.digiyak.shared.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/v1/webhooks")
public class PaymentWebhookController {

    private final PaymentGatewayRouter gatewayRouter;
    private final PaymentIntentService paymentIntentService;
    private final ObjectMapper objectMapper;

    public PaymentWebhookController(
            PaymentGatewayRouter gatewayRouter,
            PaymentIntentService paymentIntentService,
            ObjectMapper objectMapper
    ) {
        this.gatewayRouter = gatewayRouter;
        this.paymentIntentService = paymentIntentService;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/paystack")
    public WebhookResponse paystack(
            @RequestHeader(name = "x-paystack-signature", required = false) String signature,
            @RequestBody String payload
    ) {
        if (!gatewayRouter.verifyWebhookSignature(signature, payload)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_WEBHOOK_SIGNATURE",
                    "Paystack webhook signature is invalid");
        }

        JsonNode event;
        try {
            event = objectMapper.readTree(payload);
        } catch (RuntimeException ex) {
            throw ApiException.badRequest("INVALID_WEBHOOK_PAYLOAD", "Webhook body is not valid JSON");
        }
        if (!"charge.success".equals(event.path("event").asString(""))) {
            return new WebhookResponse(true, "ignored");
        }
        JsonNode data = event.path("data");
        String status = data.path("status").asString("");
        if (!"success".equalsIgnoreCase(status)) {
            return new WebhookResponse(true, "ignored");
        }
        String reference = data.path("reference").asString("");
        if (reference.isBlank()) {
            throw ApiException.badRequest("PAYMENT_REFERENCE_REQUIRED", "Webhook payment reference is missing");
        }
        paymentIntentService.confirmWebhook(
                reference,
                data.path("amount").asLong(-1),
                data.path("currency").asString(""),
                reference
        );
        return new WebhookResponse(true, "processed");
    }

    public record WebhookResponse(boolean accepted, String result) {
    }
}
