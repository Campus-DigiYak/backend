package com.digiyak.campus.api;

import com.digiyak.campus.domain.Campus;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * Container for Campus request/response DTO records (merged into {@code campus.api} to avoid single-file dto folders).
 */
public final class CampusDtos {

    private CampusDtos() {
    }

    public record CampusResponse(
            UUID id,
            String code,
            String name,
            String currency,
            double centerLat,
            double centerLng,
            int platformCutBps,
            int runnerCashCreditLimitPesewas,
            boolean active
    ) {
        public static CampusResponse from(Campus campus) {
            return new CampusResponse(
                    campus.getId(),
                    campus.getCode(),
                    campus.getName(),
                    campus.getCurrency(),
                    campus.getCenterLat(),
                    campus.getCenterLng(),
                    campus.getPlatformCutBps(),
                    campus.getRunnerCashCreditLimitPesewas(),
                    campus.isActive()
            );
        }

    }

    public record CampusZoneResponse(
            UUID id,
            UUID campusId,
            String name,
            String code,
            long baseFeePesewas
    ) {
    }

    public record LandmarkResponse(
            UUID id,
            UUID campusId,
            UUID zoneId,
            String zoneName,
            String name,
            String category,
            double lat,
            double lng,
            String instructionsHint
    ) {
    }

    public record CampusMapDataResponse(
            CampusResponse campus,
            Object boundary,
            List<CampusZoneResponse> zones,
            List<LandmarkResponse> landmarks
    ) {
    }

    public record QuoteResponse(
            long deliveryFeePesewas,
            long runnerPayoutPesewas,
            long platformCutPesewas,
            int estimatedWalkMinutes,
            long distanceMeters
    ) {
    }

    public record CreateCampusRequest(
            @NotBlank @Size(max = 32) String code,
            @NotBlank @Size(max = 150) String name,
            @DecimalMin("-90.0") @DecimalMax("90.0") double centerLat,
            @DecimalMin("-180.0") @DecimalMax("180.0") double centerLng,
            @Min(0) @Max(10000) int platformCutBps,
            @Min(0) int runnerCashCreditLimitPesewas
    ) {
    }

    public record CreateLandmarkRequest(
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Size(max = 32) String category,
            UUID zoneId,
            @DecimalMin("-90.0") @DecimalMax("90.0") double lat,
            @DecimalMin("-180.0") @DecimalMax("180.0") double lng,
            @Size(max = 255) String instructionsHint
    ) {
    }
}
