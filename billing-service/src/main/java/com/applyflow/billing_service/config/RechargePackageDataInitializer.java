package com.applyflow.billing_service.config;

import com.applyflow.billing_service.entities.RechargePackages;
import com.applyflow.billing_service.enums.PackageTier;
import com.applyflow.billing_service.repositories.RechargePackagesRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "billing.seed-packages.enabled", havingValue = "true", matchIfMissing = true)
public class RechargePackageDataInitializer implements ApplicationRunner {

    private final RechargePackagesRepository rechargePackagesRepository;
    private final BillingProperties billingProperties;

    private record SeedPackage(
            PackageTier tier,
            String code,
            String name,
            String description,
            int credits,
            int bonusCredits,
            BigDecimal price,
            boolean popular,
            boolean active,
            int displayOrder
    ) {
    }

    @Override
    public void run(@NonNull ApplicationArguments args) {
        String currency = resolveCurrency();

        List<SeedPackage> defaultPackages = List.of(
                new SeedPackage(
                        PackageTier.PLUS,
                        "PLUS_500",
                        "Plus Pack",
                        "500 one-time credits that do not expire",
                        500,
                        0,
                        new BigDecimal("99.00"),
                        true,
                        true,
                        1
                ),
                new SeedPackage(
                        PackageTier.PRO,
                        "PRO_1500",
                        "Pro Pack",
                        "1,500 one-time credits that do not expire",
                        1500,
                        0,
                        new BigDecimal("249.00"),
                        false,
                        true,
                        2
                )
        );

        int inserted = 0;
        int skipped = 0;

        for (SeedPackage spec : defaultPackages) {
            if (rechargePackagesRepository.findByCode(spec.code()).isPresent()) {
                skipped++;
                continue;
            }

            RechargePackages entity = new RechargePackages();
            entity.setTier(spec.tier());
            entity.setCode(spec.code());
            entity.setName(spec.name());
            entity.setDescription(spec.description());
            entity.setCredits(spec.credits());
            entity.setBonusCredits(spec.bonusCredits());
            entity.setPrice(spec.price());
            entity.setCurrency(currency);
            entity.setPopular(spec.popular());
            entity.setActive(spec.active());
            entity.setDisplayOrder(spec.displayOrder());

            try {
                rechargePackagesRepository.saveAndFlush(entity);
                inserted++;
                log.info("Seeded recharge package code={} tier={} price={} {} credits={}",
                        spec.code(), spec.tier(), spec.price(), currency, spec.credits() + spec.bonusCredits());
            } catch (DataIntegrityViolationException ex) {
                // Guards against concurrent startup inserting the same code (uk_recharge_packages_code)
                skipped++;
                log.debug("Recharge package code={} was already inserted concurrently", spec.code());
            }
        }

        if (inserted > 0) {
            log.info("Recharge package startup seed complete: inserted={}, skipped={}", inserted, skipped);
        } else {
            log.debug("Recharge packages already present: skipped={}", skipped);
        }
    }

    private String resolveCurrency() {
        String configured = billingProperties.getDefaultCurrency();
        return (configured != null && !configured.isBlank())
                ? configured.trim().toUpperCase(Locale.ROOT)
                : "INR";
    }
}