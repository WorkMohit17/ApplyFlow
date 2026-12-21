package com.applyflow.billing_service.entities;

import com.applyflow.billing_service.enums.PackageTier;
import jakarta.persistence.*;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Entity
@AllArgsConstructor
@NoArgsConstructor
@Table(
        name = "recharge_packages",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_recharge_packages_code", columnNames = "code")
        },
        indexes = {
                @Index(name = "idx_recharge_packages_active_display_order", columnList = "active, display_order"),
                @Index(name = "idx_recharge_packages_tier", columnList = "tier")
        }
)
public class RechargePackages {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "tier", nullable = false, length = 20)
    private PackageTier tier;

    @NotBlank
    @Size(max = 50)
    @Column(name = "code", nullable = false, length = 50)
    private String code;

    @NotBlank
    @Size(max = 100)
    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Min(1)
    @Column(name = "credits", nullable = false)
    private int credits;

    @Min(0)
    @Column(name = "bonus_credits", nullable = false)
    private int bonusCredits = 0;

    @NotNull
    @DecimalMin(value = "0.00")
    @Column(name = "price", nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @NotBlank
    @Size(min = 3, max = 3)
    @Column(name = "currency", nullable = false, length = 3)
    private String currency = "INR";

    @Column(name = "popular", nullable = false)
    private boolean popular = false;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Min(0)
    @Column(name = "display_order", nullable = false)
    private int displayOrder = 0;

    @OneToMany(mappedBy = "rechargePackage", fetch = FetchType.LAZY)
    private List<PaymentOrderEntity> paymentOrders = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public void addPaymentOrder(PaymentOrderEntity order) {
        paymentOrders.add(order);
        order.setRechargePackage(this);
    }

    public int getTotalCredits() {
        return this.credits + this.bonusCredits;
    }
}