package com.applyflow.billing_service.dtos.request;

import com.applyflow.billing_service.enums.AiFeatureType;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReserveCreditsRequest {

    @NotNull(message = "User ID is required")
    @Positive(message = "User ID must be positive")
    private Long userId;

    @NotNull(message = "Feature type is required")
    private AiFeatureType featureType;

    @Min(value = 1, message = "Amount must be at least 1")
    @Builder.Default
    private long amount = 1L;

    @NotBlank(message = "Quota reservation key is required")
    @Size(max = 120, message = "Quota reservation key must not exceed 120 characters")
    private String quotaReservationKey;

    @Positive(message = "Reference ID must be positive")
    private Long referenceId;
}