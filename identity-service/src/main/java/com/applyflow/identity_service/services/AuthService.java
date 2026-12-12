package com.applyflow.identity_service.services;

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

public interface AuthService {
    OtpSentResponseDTO requestSignupOtp(RegisterRequestDTO request);
    RegisterResponseDTO verifySignupOtp(VerifySignupOtpRequestDTO request);
    LoginResponseDTO login(LoginRequestDTO request);

    RefreshTokenResponseDTO refreshToken(RefreshTokenRequestDTO request);

    void logout(LogoutDTO request);

    ForgetPasswordResponseDTO forgetPassword(ForgetPasswordRequestDTO request);
    void resetPassword(ResetPasswordRequestDTO request);
    OtpSentResponseDTO requestForgotPasswordOtp(ForgetPasswordRequestDTO request);
    ForgetPasswordResponseDTO verifyForgotPasswordOtp(VerifyForgotPasswordOtpRequestDTO request);

    UserDTO getAccountDetails();
}
