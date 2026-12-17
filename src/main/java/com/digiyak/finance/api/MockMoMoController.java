package com.digiyak.finance.api;

import com.digiyak.finance.api.FinanceDtos.PaymentResponse;
import com.digiyak.finance.domain.PaymentIntent;
import com.digiyak.finance.internal.PaymentGatewayRouter;
import com.digiyak.finance.internal.PaymentIntentService;
import com.digiyak.shared.ApiException;
import com.digiyak.shared.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments/mock")
@Tag(name = "Mock Payments", description = "Offline-only payment approval for local and demo use")
public class MockMoMoController {

    private final PaymentIntentService paymentIntentService;
    private final PaymentGatewayRouter gatewayRouter;

    public MockMoMoController(PaymentIntentService paymentIntentService, PaymentGatewayRouter gatewayRouter) {
        this.paymentIntentService = paymentIntentService;
        this.gatewayRouter = gatewayRouter;
    }

    @PostMapping("/{reference}/approve")
    @ResponseStatus(HttpStatus.OK)
    @Operation(summary = "Approve a pending mock payment owned by the authenticated customer")
    public PaymentResponse approve(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable String reference
    ) {
        if (user == null) {
            throw ApiException.unauthorized("Authentication is required for mock payment approval");
        }
        PaymentIntent intent = paymentIntentService.approveMock(user, reference);
        return PaymentResponse.from(intent, gatewayRouter.isMockMode());
    }
}
