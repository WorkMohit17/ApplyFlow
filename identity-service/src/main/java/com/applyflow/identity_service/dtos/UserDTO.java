package com.applyflow.identity_service.dtos;

import com.applyflow.identity_service.enums.UserStatus;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class UserDTO {

    private Long id;

    private String fullName;

    private String email;

    private UserStatus status;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}