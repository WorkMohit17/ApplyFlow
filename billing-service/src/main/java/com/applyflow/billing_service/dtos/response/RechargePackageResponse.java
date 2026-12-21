package com.applyflow.billing_service.dtos.response;

import com.applyflow.billing_service.entities.RechargePackages;
import com.applyflow.billing_service.enums.PackageTier;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RechargePackageResponse {

    private Long id;
    private PackageTier tier;
    private String code;
    private String name;
    private String description;
    private int credits;
    private int bonusCredits;
    private int totalCredits;
    private BigDecimal price;
    private String currency;
    private boolean popular;
    private boolean active;
    private int displayOrder;

    public static RechargePackageResponse fromEntity(RechargePackages entity) {
        if (entity == null) {
            return null;
        }
        return RechargePackageResponse.builder()
                .id(entity.getId())
                .tier(entity.getTier())
                .code(entity.getCode())
                .name(entity.getName())
                .description(entity.getDescription())
                .credits(entity.getCredits())
                .bonusCredits(entity.getBonusCredits())
                .totalCredits(entity.getTotalCredits())
                .price(entity.getPrice())
                .currency(entity.getCurrency())
                .popular(entity.isPopular())
                .active(entity.isActive())
                .displayOrder(entity.getDisplayOrder())
                .build();
    }
}