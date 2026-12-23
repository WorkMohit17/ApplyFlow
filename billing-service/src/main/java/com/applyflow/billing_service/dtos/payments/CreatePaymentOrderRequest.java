package com.applyflow.billing_service.dtos.payments;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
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
public class CreatePaymentOrderRequest {

    @Positive(message = "Package ID must be positive")
    private Long packageId;

    @Size(max = 50, message = "Package code must not exceed 50 characters")
    private String packageCode;

    @JsonIgnore
    @AssertTrue(message = "Provide either packageId or packageCode, not both")
    public boolean isPackageSelectorValid() {
        boolean hasId = packageId != null;
        boolean hasCode = packageCode != null && !packageCode.isBlank();
        return hasId ^ hasCode;
    }
}