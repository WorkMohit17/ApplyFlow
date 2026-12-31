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
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class AuthController {

    private static final String REFRESH_TOKEN_EXPIRED_MESSAGE = "expired";

    private final AuthService authService;
    private final AccountDeletionService accountDeletionService;

    @PostMapping("/auth/register/request-otp")
    public ResponseEntity<OtpSentResponseDTO> requestSignupOtp(@Valid @RequestBody RegisterRequestDTO request) {
        OtpSentResponseDTO responseDTO = authService.requestSignupOtp(request);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(responseDTO);
    }

    @PostMapping("/auth/register/verify-otp")
    public ResponseEntity<RegisterResponseDTO> verifySignupOtp(
            @Valid @RequestBody VerifySignupOtpRequestDTO request
    ) {
        RegisterResponseDTO responseDTO = authService.verifySignupOtp(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(responseDTO);
    }

    @PostMapping("/auth/login")
    public ResponseEntity<LoginResponseDTO> login(
            @Valid @RequestBody LoginRequestDTO request
    ) {
        LoginResponseDTO responseDTO = authService.login(request);
        return ResponseEntity.ok(responseDTO);
    }

    @PostMapping("/auth/refresh")
    public ResponseEntity<RefreshTokenResponseDTO> refresh(
            @RequestBody(required = false) RefreshTokenRequestDTO request
    ) {
        if (request == null || request.getRefreshToken() == null || request.getRefreshToken().isBlank()) {
            throw new InvalidTokenException(REFRESH_TOKEN_EXPIRED_MESSAGE);
        }

        RefreshTokenResponseDTO responseDTO = authService.refreshToken(request);
        return ResponseEntity.ok(responseDTO);
    }

    @PostMapping("/auth/logout")
    public ResponseEntity<Void> logout(
            @RequestBody(required = false) LogoutDTO request
    ) {
        if (request != null && request.getRefreshToken() != null && !request.getRefreshToken().isBlank()) {
            authService.logout(request);
        }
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
            @AuthenticationPrincipal UserEntity currentUser
    ) {
        if (currentUser == null) {
            throw new InvalidTokenException("Unauthenticated request.");
        }
        AccountDeletionResponse deletionResponse = accountDeletionService.deleteAccount(currentUser.getId());
        return ResponseEntity.ok(deletionResponse);
    }
}