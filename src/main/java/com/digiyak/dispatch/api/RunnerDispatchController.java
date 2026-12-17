package com.digiyak.dispatch.api;

import com.digiyak.delivery.DeliveryModuleApi;
import com.digiyak.dispatch.api.DispatchDtos.RunnerAssignmentResponse;
import com.digiyak.shared.ApiException;
import com.digiyak.shared.AuthenticatedUser;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Runner read endpoint for campus-scoped open deliveries.
 */
@RestController
@RequestMapping("/api/v1/dispatch/assignments")
@PreAuthorize("hasRole('RUNNER')")
public class RunnerDispatchController {

    private final DeliveryModuleApi deliveryModuleApi;

    public RunnerDispatchController(DeliveryModuleApi deliveryModuleApi) {
        this.deliveryModuleApi = deliveryModuleApi;
    }

    @GetMapping("/open")
    public List<RunnerAssignmentResponse> listOpenAssignments(
            @AuthenticationPrincipal AuthenticatedUser runner
    ) {
        if (runner.campusId() == null) {
            throw ApiException.forbidden("RUNNER_CAMPUS_REQUIRED", "Runner account must belong to a campus");
        }
        return deliveryModuleApi.listOpenDeliveries(runner.campusId()).stream()
                .map(RunnerAssignmentResponse::from)
                .toList();
    }
}
