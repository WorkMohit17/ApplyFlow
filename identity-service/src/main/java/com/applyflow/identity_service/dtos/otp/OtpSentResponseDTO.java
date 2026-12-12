package com.applyflow.identity_service.dtos.otp;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class OtpSentResponseDTO {
    private String message;
    private int expiresInSeconds;
    private int resendAvailableInSeconds;
}