package com.applyflow.billing_service.config;

import com.applyflow.billing_service.enums.AiFeatureType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.util.EnumMap;
import java.util.Map;

@Getter
@Setter
@Component
@Validated
@ConfigurationProperties(prefix = "billing")
public class BillingProperties {

    private static final Map<AiFeatureType, Long> DEFAULT_FEATURE_COSTS = createDefaultFeatureCosts();

    @Min(value = 0, message = "Monthly free credits cannot be negative")
    private int monthlyFreeCredits = 50;

    @Min(value = 1, message = "Reservation timeout must be at least 1 minute")
    private int reservationTimeoutMinutes = 15;

    @NotBlank(message = "Default currency is required")
    @Size(min = 3, max = 3, message = "Currency must be a 3-letter ISO code")
    private String defaultCurrency = "INR";

    @NotNull(message = "Feature cost map is required")
    private Map<AiFeatureType, Long> featureCosts = createDefaultFeatureCosts();

    @Valid
    @NotNull(message = "Razorpay configuration is required")
    private Razorpay razorpay = new Razorpay();

    public long getCreditCost(AiFeatureType featureType) {
        if (featureType == null) {
            throw new IllegalArgumentException("AiFeatureType is required to resolve credit cost");
        }
        Long configured = (featureCosts != null) ? featureCosts.get(featureType) : null;
        if (configured != null) {
            if (configured < 0L) {
                throw new IllegalStateException("Configured credit cost cannot be negative for feature: " + featureType);
            }
            return configured;
        }
        return DEFAULT_FEATURE_COSTS.getOrDefault(featureType, 0L);
    }

    private static Map<AiFeatureType, Long> createDefaultFeatureCosts() {
        Map<AiFeatureType, Long> defaults = new EnumMap<>(AiFeatureType.class);
        defaults.put(AiFeatureType.RESUME_EXTRACTION, 10L);
        defaults.put(AiFeatureType.JOB_EXTRACTION, 10L);
        defaults.put(AiFeatureType.RESUME_COMPARISON, 15L);
        defaults.put(AiFeatureType.NONE, 0L);
        return defaults;
    }

    @Getter
    @Setter
    public static class Razorpay {

        @NotBlank(message = "Razorpay base URL is required")
        private String baseUrl = "https://api.razorpay.com";

        private String keyId;
        private String keySecret;
        private String webhookSecret;

        @Min(value = 500, message = "Razorpay connect timeout must be at least 500 ms")
        private long connectTimeoutMs = 5000L;

        @Min(value = 1000, message = "Razorpay read timeout must be at least 1000 ms")
        private long readTimeoutMs = 10000L;

        @Min(value = 1, message = "Reconciliation min age must be at least 1 minute")
        private int reconciliationMinAgeMinutes = 2;

        @Min(value = 10, message = "Order expiry must be at least 10 minutes")
        private int orderExpiryMinutes = 60;

        public boolean isApiConfigured() {
            return keyId != null && !keyId.isBlank()
                    && keySecret != null && !keySecret.isBlank();
        }
    }
}