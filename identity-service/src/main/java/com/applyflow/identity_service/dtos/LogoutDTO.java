package com.applyflow.identity_service.dtos;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class LogoutDTO {

    @JsonAlias("refresh_token")
    @NotBlank(message = "Refresh token is required")
    private String refreshToken;
}
