package com.applyflow.identity_service.services.impl;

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
import com.applyflow.identity_service.entities.OTPVerificationEntity;
import com.applyflow.identity_service.entities.RefreshTokenEntity;
import com.applyflow.identity_service.entities.UserEntity;
import com.applyflow.identity_service.enums.OTPPurpose;
import com.applyflow.identity_service.enums.UserStatus;
import com.applyflow.identity_service.exceptions.AccountInactiveException;
import com.applyflow.identity_service.exceptions.BadRequestException;
import com.applyflow.identity_service.exceptions.InvalidTokenException;
import com.applyflow.identity_service.exceptions.ResourceAlreadyExistsException;
import com.applyflow.identity_service.publisher.IdentityEventPublisher;
import com.applyflow.identity_service.repositories.RefreshTokenRepository;
import com.applyflow.identity_service.repositories.UserRepository;
import com.applyflow.identity_service.services.AuthService;
import com.applyflow.identity_service.services.JwtService;
import com.applyflow.identity_service.services.OtpService;
import com.applyflow.identity_service.services.UserService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final IdentityEventPublisher identityEventPublisher;
    private final AuthenticationManager authenticationManager;
    private final PasswordEncoder passwordEncoder;
    private final ModelMapper mapper;

    private final JwtService jwtService;
    private final UserService userService;
    private final OtpService otpService;

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;

    @Value("${jwt.refresh-token.expiration-days}")
    private long refreshTokenValidityDays;

    @Override
    public OtpSentResponseDTO requestSignupOtp(RegisterRequestDTO request) {
        String normalizedEmail = normalizeEmail(request.getEmail());

        if (userRepository.findByEmail(normalizedEmail).isPresent()) {
            throw new ResourceAlreadyExistsException("User with email " + normalizedEmail + " already exists.");
        }

        String encodedPassword = passwordEncoder.encode(request.getPassword());
        otpService.generateAndSendOtp(
                normalizedEmail,
                OTPPurpose.REGISTRATION,
                request.getFullName().trim(),
                encodedPassword
        );

        return new OtpSentResponseDTO(
                "Verification OTP sent to " + normalizedEmail,
                OtpServiceImpl.OTP_EXPIRATION_MINUTES * 60,
                OtpServiceImpl.RESEND_COOLDOWN_SECONDS
        );
    }

    @Override
    @Transactional
    public RegisterResponseDTO verifySignupOtp(VerifySignupOtpRequestDTO request) {
        String normalizedEmail = normalizeEmail(request.getEmail());

        if (userRepository.findByEmail(normalizedEmail).isPresent()) {
            throw new ResourceAlreadyExistsException("User with email " + normalizedEmail + " already exists.");
        }

        OTPVerificationEntity verifiedOtp = otpService.verifyAndConsumeOtp(
                normalizedEmail,
                OTPPurpose.REGISTRATION,
                request.getOtp()
        );

        LocalDateTime now = LocalDateTime.now();

        UserEntity user = new UserEntity();
        user.setFullName(verifiedOtp.getPendingFullName());
        user.setEmail(normalizedEmail);
        user.setPasswordHash(verifiedOtp.getPendingPasswordHash());
        user.setStatus(UserStatus.ACTIVE);
        user.setEmailVerifiedAt(now);
        user.setLastLoginAt(now);

        UserEntity saved = userRepository.save(user);

        UserDTO userDTO = mapper.map(saved, UserDTO.class);

        publishAfterCommit(() -> identityEventPublisher.publishUserRegistered(saved));

        String accessToken = jwtService.generateAccessToken(saved);
        String refreshToken = issueAndPersistRefreshToken(saved);

        return new RegisterResponseDTO(userDTO, accessToken, refreshToken);
    }

    @Override
    @Transactional
    public LoginResponseDTO login(LoginRequestDTO request) {
        String normalizedEmail = normalizeEmail(request.getEmail());

        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(normalizedEmail, request.getPassword())
        );

        if (!(authentication.getPrincipal() instanceof UserEntity user)) {
            throw new BadCredentialsException("Invalid email or password.");
        }

        validateUserIsActive(user);

        user.setLastLoginAt(LocalDateTime.now());
        userRepository.save(user);

        refreshTokenRepository.revokeAllActiveByUserId(user.getId(), LocalDateTime.now());

        String accessToken = jwtService.generateAccessToken(user);
        String refreshToken = issueAndPersistRefreshToken(user);

        return new LoginResponseDTO(accessToken, refreshToken);
    }

    @Override
    @Transactional(noRollbackFor = InvalidTokenException.class)
    public RefreshTokenResponseDTO refreshToken(RefreshTokenRequestDTO request) {
        String incomingToken = request.getRefreshToken();
        Long userId = parseRefreshUserIdSafely(incomingToken);
        String tokenHash = hashValue(incomingToken);

        RefreshTokenEntity storedToken = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new InvalidTokenException("Invalid refresh token."));

        LocalDateTime now = LocalDateTime.now();

        if (storedToken.isRevoked()) {
            refreshTokenRepository.revokeAllActiveByUserId(userId, now);
            throw new InvalidTokenException("Refresh token reuse detected. All sessions revoked.");
        }

        if (storedToken.isExpired()) {
            throw new InvalidTokenException("Refresh token has expired.");
        }

        UserEntity user = userService.getUserById(userId);
        validateUserIsActive(user);

        storedToken.revoke(now);
        refreshTokenRepository.save(storedToken);

        String newAccessToken = jwtService.generateAccessToken(user);
        String newRefreshToken = issueAndPersistRefreshToken(user);

        return new RefreshTokenResponseDTO(newAccessToken, newRefreshToken);
    }

    @Override
    @Transactional
    public void logout(LogoutDTO request) {
        String incomingToken = request.getRefreshToken();
        Long tokenUserId = parseRefreshUserIdSafely(incomingToken);

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof UserEntity currentUser) {
            if (!currentUser.getId().equals(tokenUserId)) {
                throw new InvalidTokenException("Refresh token does not belong to the authenticated user.");
            }
        }

        String tokenHash = hashValue(incomingToken);
        refreshTokenRepository.findByTokenHash(tokenHash).ifPresent(token -> {
            if (!token.isRevoked()) {
                token.revoke(LocalDateTime.now());
                refreshTokenRepository.save(token);
            }
        });
    }

    @Override
    @Transactional
    public void resetPassword(ResetPasswordRequestDTO request) {
        Claims claims;
        try {
            claims = jwtService.parsePasswordResetToken(request.getResetToken());
        } catch (JwtException | IllegalArgumentException ex) {
            throw new BadRequestException("Invalid or expired password reset token.");
        }

        Long userId = Long.valueOf(claims.getSubject());
        String tokenFingerprint = claims.get("pwd_fp", String.class);

        UserEntity user = userService.getUserById(userId);
        validateUserIsActive(user);

        String currentFingerprint = hashValue(user.getPasswordHash());
        if (tokenFingerprint == null || !MessageDigest.isEqual(
                tokenFingerprint.getBytes(StandardCharsets.UTF_8),
                currentFingerprint.getBytes(StandardCharsets.UTF_8))) {
            throw new BadRequestException("Password reset token has already been used or is invalid.");
        }

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        refreshTokenRepository.revokeAllActiveByUserId(userId, LocalDateTime.now());
    }

    @Override
    public OtpSentResponseDTO requestForgotPasswordOtp(ForgetPasswordRequestDTO request) {
        String normalizedEmail = normalizeEmail(request.getEmail());

        userRepository.findByEmail(normalizedEmail).ifPresent(user -> {
            if (user.getStatus() == UserStatus.ACTIVE) {
                otpService.generateAndSendOtp(
                        normalizedEmail,
                        OTPPurpose.PASSWORD_RESET,
                        user.getFullName(),
                        user.getPasswordHash()
                );
            }
        });

        return new OtpSentResponseDTO(
                "If an active account exists for " + normalizedEmail + ", a verification OTP has been sent.",
                OtpServiceImpl.OTP_EXPIRATION_MINUTES * 60,
                OtpServiceImpl.RESEND_COOLDOWN_SECONDS
        );
    }

    @Override
    @Transactional
    public ForgetPasswordResponseDTO verifyForgotPasswordOtp(VerifyForgotPasswordOtpRequestDTO request) {
        String normalizedEmail = normalizeEmail(request.getEmail());

        otpService.verifyAndConsumeOtp(
                normalizedEmail,
                OTPPurpose.PASSWORD_RESET,
                request.getOtp()
        );

        UserEntity user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new BadRequestException("Invalid password reset request."));
        validateUserIsActive(user);

        String passwordFingerprint = hashValue(user.getPasswordHash());
        String resetToken = jwtService.generatePasswordResetToken(user, passwordFingerprint);

        return new ForgetPasswordResponseDTO(resetToken);
    }

    @Override
    public UserDTO getAccountDetails() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof UserEntity principal)) {
            throw new BadCredentialsException("Unauthenticated request.");
        }

        UserEntity freshUser = userService.getUserById(principal.getId());
        return mapper.map(freshUser, UserDTO.class);
    }

    private void publishAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private String issueAndPersistRefreshToken(UserEntity user) {
        String rawRefreshToken = jwtService.generateRefreshToken(user);

        RefreshTokenEntity entity = new RefreshTokenEntity();
        entity.setUser(user);
        entity.setTokenHash(hashValue(rawRefreshToken));
        entity.setExpiresAt(LocalDateTime.now().plusDays(refreshTokenValidityDays));

        refreshTokenRepository.save(entity);
        return rawRefreshToken;
    }

    private Long parseRefreshUserIdSafely(String token) {
        try {
            return jwtService.getUserIdFromRefreshToken(token);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new InvalidTokenException("Invalid or expired refresh token.");
        }
    }

    private void validateUserIsActive(UserEntity user) {
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new AccountInactiveException("User account is not active. Current status: " + user.getStatus());
        }
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase();
    }

    private String hashValue(String rawValue) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(rawValue.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashBytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }
}