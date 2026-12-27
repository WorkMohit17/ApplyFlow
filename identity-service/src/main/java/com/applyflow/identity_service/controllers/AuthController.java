package com.applyflow.identity_service.controllers;

import com.applyflow.identity_service.dtos.AccountDeletionResponse;
import com.applyflow.identity_service.dtos.LogoutDTO;
import com.applyflow.identity_service.dtos.UserDTO;
import com.applyflow.identity_service.dtos.login.LoginRequestDTO;
import com.applyflow.identity_service.dtos.login.LoginResponseDTO;
import com.applyflow.identity_service.dtos.otp.OtpSentResponseDTO;
import com.applyflow.identity_service.dtos.password_forget.ForgetPasswordRequestDTO;
import com.applyflow.identity_service.dtos.password_forget.ForgetPasswordResponseDTO;
import com.applyflow.identity_service.dtos.password_forget.VerifyForgotPasswordOtpRequestDTO;
import com.applyflow.identity_service.dtos.password_reset.ResetPasswordRequestDTO;
import com.applyflow.identity_service.dtos.refresh_token.RefreshTokenRequestDTO;
import com.applyflow.identity_service.dtos.refresh_token.RefreshTokenResponseDTO;
import com.applyflow.identity_service.dtos.register.RegisterRequestDTO;
import com.applyflow.identity_service.dtos.register.RegisterResponseDTO;
import com.applyflow.identity_service.dtos.register.VerifySignupOtpRequestDTO;
import com.applyflow.identity_service.entities.UserEntity;
import com.applyflow.identity_service.exceptions.InvalidTokenException;
import com.applyflow.identity_service.services.AccountDeletionService;
import com.applyflow.identity_service.services.AuthService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;

@RestController
@RequiredArgsConstructor
@Slf4j
public class AuthController {

    private static final String ACCESS_TOKEN_COOKIE_NAME = "accessToken";
    private static final String REFRESH_TOKEN_COOKIE_NAME = "refreshToken";
    private static final String ACCESS_COOKIE_PATH = "/";

    private final AuthService authService;
    private final AccountDeletionService accountDeletionService;

    @Value("${server.servlet.context-path:}")
    private String contextPath;

    @Value("${jwt.access-token.expiration-ms}")
    private long accessTokenExpirationMs;

    @Value("${jwt.refresh-token.expiration-days}")
    private long refreshTokenExpirationDays;

    @Value("${app.cookie.secure:false}")
    private boolean cookieSecure;

    @Value("${app.cookie.domain:}")
    private String cookieDomain;

    @PostMapping("/auth/register/request-otp")
    public ResponseEntity<OtpSentResponseDTO> requestSignupOtp(@Valid @RequestBody RegisterRequestDTO request) {
        OtpSentResponseDTO responseDTO = authService.requestSignupOtp(request);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(responseDTO);
    }

    @PostMapping("/auth/register/verify-otp")
    public ResponseEntity<Void> verifySignupOtp(
            @Valid @RequestBody VerifySignupOtpRequestDTO request,
            HttpServletResponse response
    ) {
        RegisterResponseDTO responseDTO = authService.verifySignupOtp(request);
        clearAuthCookies(response);
        setAuthCookies(response, responseDTO.getAccessToken(), responseDTO.getRefreshToken());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/auth/login")
    public ResponseEntity<Void> login(
            @Valid @RequestBody LoginRequestDTO request,
            HttpServletResponse response
    ) {
        LoginResponseDTO responseDTO = authService.login(request);
        clearAuthCookies(response);
        setAuthCookies(response, responseDTO.getAccessToken(), responseDTO.getRefreshToken());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/auth/refresh")
    public ResponseEntity<Void> refresh(
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        String resolvedToken = extractCookieValue(request)
                .orElseThrow(() -> new InvalidTokenException("Refresh token is missing."));

        RefreshTokenResponseDTO responseDTO = authService.refreshToken(new RefreshTokenRequestDTO(resolvedToken));
        clearAuthCookies(response);
        setAuthCookies(response, responseDTO.getAccessToken(), responseDTO.getRefreshToken());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/auth/logout")
    public ResponseEntity<Void> logout(
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        extractCookieValue(request)
                .ifPresent(token -> authService.logout(new LogoutDTO(token)));

        clearAuthCookies(response);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/auth/password/forgot/request-otp")
    public ResponseEntity<OtpSentResponseDTO> requestForgotPasswordOtp(
            @Valid @RequestBody ForgetPasswordRequestDTO request
    ) {
        OtpSentResponseDTO responseDTO = authService.requestForgotPasswordOtp(request);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(responseDTO);
    }

    @PostMapping("/auth/password/forgot/verify-otp")
    public ResponseEntity<ForgetPasswordResponseDTO> verifyForgotPasswordOtp(
            @Valid @RequestBody VerifyForgotPasswordOtpRequestDTO request
    ) {
        return ResponseEntity.ok(authService.verifyForgotPasswordOtp(request));
    }

    @PostMapping("/auth/password/reset")
    public ResponseEntity<Void> resetPassword(
            @Valid @RequestBody ResetPasswordRequestDTO request
    ) {
        authService.resetPassword(request);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/users/me")
    public ResponseEntity<UserDTO> getAccountDetails() {
        return ResponseEntity.ok(authService.getAccountDetails());
    }

    @DeleteMapping("/users/me")
    public ResponseEntity<AccountDeletionResponse> deleteAccount(
            @AuthenticationPrincipal UserEntity currentUser,
            HttpServletResponse response
    ) {
        if (currentUser == null) {
            throw new InvalidTokenException("Unauthenticated request.");
        }
        AccountDeletionResponse deletionResponse = accountDeletionService.deleteAccount(currentUser.getId());
        clearAuthCookies(response);
        return ResponseEntity.ok(deletionResponse);
    }

    private Optional<String> extractCookieValue(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            log.info("cookies are null!");
            return Optional.empty();
        }
        return Arrays.stream(cookies)
                .filter(cookie -> REFRESH_TOKEN_COOKIE_NAME.equals(cookie.getName()))
                .map(Cookie::getValue)
                .filter(val -> val != null && !val.isBlank())
                .findFirst();
    }

    private String getRefreshCookiePath() {
        return (contextPath == null ? "" : contextPath) + "/auth";
    }

    private void setAuthCookies(HttpServletResponse response, String accessToken, String refreshToken) {
        addCookie(response, ACCESS_TOKEN_COOKIE_NAME, accessToken, ACCESS_COOKIE_PATH, Duration.ofMillis(accessTokenExpirationMs));
        addCookie(response, REFRESH_TOKEN_COOKIE_NAME, refreshToken, getRefreshCookiePath(), Duration.ofDays(refreshTokenExpirationDays));
    }

    private void clearAuthCookies(HttpServletResponse response) {
        addCookie(response, ACCESS_TOKEN_COOKIE_NAME, "", ACCESS_COOKIE_PATH, Duration.ZERO);
        addCookie(response, REFRESH_TOKEN_COOKIE_NAME, "", getRefreshCookiePath(), Duration.ZERO);
    }

    private void addCookie(HttpServletResponse response, String name, String value, String path, Duration maxAge) {
        ResponseCookie cookie = buildCookie(name, value, path, maxAge);
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private ResponseCookie buildCookie(String name, String value, String path, Duration maxAge) {
        ResponseCookie.ResponseCookieBuilder builder = ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite(cookieSecure ? "None" : "Lax")
                .path(path)
                .maxAge(maxAge);

        if (cookieDomain != null && !cookieDomain.isBlank()) {
            builder.domain(cookieDomain.trim());
        }
        return builder.build();
    }
}