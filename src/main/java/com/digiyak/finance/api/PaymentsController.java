package com.digiyak.finance.api;

import com.digiyak.finance.api.FinanceDtos.InitializePaymentRequest;
import com.digiyak.finance.api.FinanceDtos.PaymentResponse;
import com.digiyak.finance.api.FinanceDtos.VerifyPaymentRequest;
import com.digiyak.finance.domain.PaymentIntent;
import com.digiyak.finance.internal.PaymentGatewayRouter;
import com.digiyak.finance.internal.PaymentIntentService;
import com.digiyak.shared.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments/paystack")
@Tag(name = "Payments", description = "Authenticated delivery payment collection")
public class PaymentsController {

    private final PaymentIntentService paymentIntentService;
    private final PaymentGatewayRouter gatewayRouter;

    public PaymentsController(PaymentIntentService paymentIntentService, PaymentGatewayRouter gatewayRouter) {
        this.paymentIntentService = paymentIntentService;
        this.gatewayRouter = gatewayRouter;
    }

    @PostMapping("/initialize")
    @Operation(summary = "Initialize payment for an owned delivery using its server-calculated fee")
    public PaymentResponse initialize(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody InitializePaymentRequest request
    ) {
        PaymentIntent intent = paymentIntentService.initialize(user, request.deliveryRequestId(), idempotencyKey);
        return PaymentResponse.from(intent, gatewayRouter.isMockMode());
    }

    @PostMapping("/verify")
    @Operation(summary = "Verify payment against the persisted intent and provider")
    public PaymentResponse verify(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody VerifyPaymentRequest request
    ) {
        PaymentIntent intent = paymentIntentService.verify(user, request.reference());
        return PaymentResponse.from(intent, gatewayRouter.isMockMode());
    }
}
