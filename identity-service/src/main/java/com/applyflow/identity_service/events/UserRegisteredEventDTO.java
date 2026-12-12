package com.applyflow.identity_service.events;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserRegisteredEventDTO {

    private Long userId;
    private String email;
    private String fullName;
    private String role;
    private String status;
    private String registeredAt;
}