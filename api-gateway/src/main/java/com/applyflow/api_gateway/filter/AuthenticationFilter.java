package com.applyflow.api_gateway.filter;

import com.applyflow.api_gateway.security.JwtUtil;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpCookie;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class AuthenticationFilter implements GlobalFilter, Ordered {

    private static final String USER_ID_HEADER = "X-User-Id";
    private static final String BEARER_PREFIX = "Bearer ";
    private static final String ACCESS_TOKEN_COOKIE_NAME = "accessToken";

    private static final List<String> PUBLIC_PATHS = List.of(
            "/api/v1/auth/register/request-otp",
            "/api/v1/auth/register/verify-otp",
            "/api/v1/auth/login",
            "/api/v1/auth/refresh",
            "/api/v1/auth/logout",
            "/api/v1/auth/password/forgot/request-otp",
            "/api/v1/auth/password/forgot/verify-otp",
            "/api/v1/auth/password/reset",
            "/api/v1/billing/webhooks/razorpay",
            "/api/v1/billing/packages"
    );

    private final JwtUtil jwtUtil;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, @NonNull GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();

        if (request.getMethod() == HttpMethod.OPTIONS) {
            return chain.filter(exchange);
        }

        ServerHttpRequest sanitizedRequest = request.mutate()
                .headers(headers -> headers.remove(USER_ID_HEADER))
                .build();

        if (isPublicPath(path)) {
            return chain.filter(exchange.mutate().request(sanitizedRequest).build());
        }

        Optional<String> tokenOpt = resolveAccessToken(sanitizedRequest);
        if (tokenOpt.isEmpty()) {
            return onUnauthorized(exchange, "Missing or invalid access token.");
        }

        try {
            Long userId = jwtUtil.validateAccessTokenAndExtractUserId(tokenOpt.get());

            ServerHttpRequest authenticatedRequest = sanitizedRequest.mutate()
                    .headers(headers -> headers.set(USER_ID_HEADER, String.valueOf(userId)))
                    .build();

            return chain.filter(exchange.mutate().request(authenticatedRequest).build());

        } catch (ExpiredJwtException ex) {
            return onUnauthorized(exchange, "JWT token has expired.");
        } catch (JwtException | IllegalArgumentException ex) {
            log.warn("JWT validation failed for path {}: {}", path, ex.getMessage());
            return onUnauthorized(exchange, "Invalid JWT access token.");
        }
    }

    private Optional<String> resolveAccessToken(ServerHttpRequest request) {
        String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader != null && authHeader.startsWith(BEARER_PREFIX)) {
            String bearerToken = authHeader.substring(BEARER_PREFIX.length()).trim();
            if (!bearerToken.isEmpty()) {
                return Optional.of(bearerToken);
            }
        }

        HttpCookie accessCookie = request.getCookies().getFirst(ACCESS_TOKEN_COOKIE_NAME);
        if (accessCookie != null && !accessCookie.getValue().isBlank()) {
            return Optional.of(accessCookie.getValue().trim());
        }

        return Optional.empty();
    }

    private boolean isPublicPath(String path) {
        if (path == null || path.isEmpty()) {
            return false;
        }
        String normalizedPath = (path.length() > 1 && path.endsWith("/"))
                ? path.substring(0, path.length() - 1)
                : path;
        return PUBLIC_PATHS.contains(normalizedPath);
    }

    private Mono<Void> onUnauthorized(ServerWebExchange exchange, String message) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        String timestamp = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString();
        String escapedMessage = message.replace("\"", "\\\"");
        String body = """
                {"timeStamp":"%s","error":{"status":"401 UNAUTHORIZED","message":"%s"}}
                """.formatted(timestamp, escapedMessage).trim();

        DataBuffer buffer = response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        return -100;
    }
}