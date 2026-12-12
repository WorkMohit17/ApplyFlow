package com.applyflow.identity_service.dtos.register;

import com.applyflow.identity_service.dtos.UserDTO;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class RegisterResponseDTO {

    private UserDTO user;
    private String accessToken;
    private String refreshToken;
}