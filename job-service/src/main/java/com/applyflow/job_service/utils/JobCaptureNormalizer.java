package com.applyflow.job_service.utils;

import com.applyflow.job_service.dtos.request.JobCaptureRequest;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class JobCaptureNormalizer {

    private static final int MIN_RAW_TEXT_LENGTH = 20;
    private static final int MAX_URL_LENGTH = 1000;
    private static final int MAX_PAGE_TITLE_LENGTH = 255;
    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 100;

    private static final Set<String> TRACKING_PARAMS = Set.of(
            "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "utm_id",
            "ref", "refid", "trk", "trkinfo", "fbclid", "gclid", "msclkid",
            "mc_cid", "mc_eid", "igshid", "li_fat_id", "si"
    );

    public void validateCaptureInput(Long userId, JobCaptureRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Capture request body must not be null");
        }
        validateCaptureInput(userId, request.pageUrl(), request.rawText());

        if (request.idempotencyKey() != null && request.idempotencyKey().trim().length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new IllegalArgumentException(
                    "idempotencyKey must not exceed " + MAX_IDEMPOTENCY_KEY_LENGTH + " characters"
            );
        }
    }

    public void validateCaptureInput(Long userId, String pageUrl, String rawText) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("Valid authenticated userId is required");
        }
        if (pageUrl == null || pageUrl.isBlank()) {
            throw new IllegalArgumentException("pageUrl must not be blank");
        }
        if (pageUrl.trim().length() > MAX_URL_LENGTH) {
            throw new IllegalArgumentException("pageUrl must not exceed " + MAX_URL_LENGTH + " characters");
        }
        if (rawText == null || rawText.trim().length() < MIN_RAW_TEXT_LENGTH) {
            throw new IllegalArgumentException(
                    "rawText must contain at least " + MIN_RAW_TEXT_LENGTH + " characters of job posting content"
            );
        }

        try {
            URI uri = new URI(pageUrl.trim());
            String scheme = uri.getScheme();
            if (scheme == null
                    || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))
                    || uri.getHost() == null
                    || uri.getHost().isBlank()) {
                throw new IllegalArgumentException("pageUrl must be a valid HTTP or HTTPS URL");
            }
        } catch (URISyntaxException ex) {
            throw new IllegalArgumentException("Invalid pageUrl syntax: " + pageUrl, ex);
        }
    }

    public String normalizeUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new IllegalArgumentException("rawUrl must not be blank");
        }
        try {
            URI uri = new URI(rawUrl.trim());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null || host.isBlank()) {
                throw new IllegalArgumentException("URL must include valid scheme and host: " + rawUrl);
            }

            String normalizedScheme = scheme.toLowerCase(Locale.ROOT);
            String normalizedHost = host.toLowerCase(Locale.ROOT);
            int port = uri.getPort();
            boolean isDefaultPort = (normalizedScheme.equals("http") && port == 80)
                    || (normalizedScheme.equals("https") && port == 443);

            String path = uri.getPath();
            if (path == null || path.isEmpty()) {
                path = "/";
            } else if (path.length() > 1 && path.endsWith("/")) {
                path = path.substring(0, path.length() - 1);
            }

            String cleanedQuery = cleanQueryParameters(uri.getRawQuery());

            URI normalized = new URI(
                    normalizedScheme,
                    null,
                    normalizedHost,
                    isDefaultPort ? -1 : port,
                    path,
                    cleanedQuery,
                    null
            );

            String result = normalized.toString();
            if (result.length() > MAX_URL_LENGTH) {
                throw new IllegalArgumentException("Normalized URL exceeds " + MAX_URL_LENGTH + " characters");
            }
            return result;
        } catch (URISyntaxException ex) {
            throw new IllegalArgumentException("Failed to normalize URL: " + rawUrl, ex);
        }
    }

    public String extractSourceDomain(String canonicalUrl) {
        return resolveSourceDomain(null, canonicalUrl);
    }

    public String resolveSourceDomain(String providedDomain, String canonicalUrl) {
        String domain;
        if (providedDomain != null && !providedDomain.isBlank()) {
            domain = providedDomain.trim().toLowerCase(Locale.ROOT);
        } else {
            URI uri = URI.create(normalizeUrl(canonicalUrl));
            domain = uri.getHost().toLowerCase(Locale.ROOT);
        }
        return domain.startsWith("www.") ? domain.substring(4) : domain;
    }

    public String normalizePageTitle(String pageTitle) {
        if (pageTitle == null || pageTitle.isBlank()) {
            return null;
        }
        String collapsed = pageTitle.trim().replaceAll("\\s+", " ");
        return collapsed.length() > MAX_PAGE_TITLE_LENGTH
                ? collapsed.substring(0, MAX_PAGE_TITLE_LENGTH)
                : collapsed;
    }

    public String normalizeRawText(String rawText) {
        if (rawText == null) {
            return null;
        }
        return rawText.trim();
    }

    public String computeUrlHash(String canonicalUrl) {
        return sha256(normalizeUrl(canonicalUrl));
    }

    public String computeRawTextHash(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            throw new IllegalArgumentException("rawText must not be blank when computing hash");
        }
        String collapsed = rawText.trim().replaceAll("\\s+", " ");
        return sha256(collapsed);
    }

    public String computeContentHash(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            throw new IllegalArgumentException("rawText must not be blank when computing content hash");
        }
        String canonicalText = rawText.trim()
                .replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
        return sha256(canonicalText);
    }

    public String resolveIdempotencyKey(String providedKey, Long userId, String urlHash) {
        if (providedKey != null && !providedKey.isBlank()) {
            String trimmed = providedKey.trim();
            if (trimmed.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
                throw new IllegalArgumentException(
                        "idempotencyKey must not exceed " + MAX_IDEMPOTENCY_KEY_LENGTH + " characters"
                );
            }
            return trimmed;
        }
        return sha256(userId + ":" + urlHash + ":" + LocalDate.now());
    }

    public String normalizeCompanyDomain(String rawDomainOrUrl) {
        if (rawDomainOrUrl == null || rawDomainOrUrl.isBlank()) {
            return null;
        }
        String candidate = rawDomainOrUrl.trim().toLowerCase(Locale.ROOT);
        if (candidate.startsWith("http://") || candidate.startsWith("https://")) {
            try {
                String host = new URI(candidate).getHost();
                if (host != null && !host.isBlank()) {
                    candidate = host.toLowerCase(Locale.ROOT);
                }
            } catch (URISyntaxException ignored) {
                // Fall back to string cleanup below
            }
        }
        int slashIdx = candidate.indexOf('/');
        if (slashIdx >= 0) {
            candidate = candidate.substring(0, slashIdx);
        }
        return candidate.startsWith("www.") ? candidate.substring(4) : candidate;
    }

    public String toSkillSlug(String skillName) {
        if (skillName == null || skillName.isBlank()) {
            throw new IllegalArgumentException("Skill name must not be blank");
        }
        String normalized = skillName.trim()
                .toLowerCase(Locale.ROOT)
                .replace("+", "-plus")
                .replace("#", "-sharp")
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");

        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Unable to generate valid slug for skill: " + skillName);
        }
        return normalized;
    }

    public String sha256(String input) {
        if (input == null) {
            throw new IllegalArgumentException("SHA-256 input must not be null");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    private String cleanQueryParameters(String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return null;
        }
        String filtered = Arrays.stream(rawQuery.split("&"))
                .filter(param -> !param.isBlank())
                .filter(param -> {
                    int eqIdx = param.indexOf('=');
                    String key = (eqIdx >= 0 ? param.substring(0, eqIdx) : param).toLowerCase(Locale.ROOT);
                    return !TRACKING_PARAMS.contains(key) && !key.startsWith("utm_");
                })
                .sorted()
                .collect(Collectors.joining("&"));

        return filtered.isEmpty() ? null : filtered;
    }
}