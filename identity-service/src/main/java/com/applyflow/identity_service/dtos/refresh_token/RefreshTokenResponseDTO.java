package com.applyflow.identity_service.dtos.refresh_token;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class RefreshTokenResponseDTO {

    private String accessToken;
    private String refreshToken;
}