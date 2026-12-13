package com.applyflow.profile_service.dtos.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CertificationResponse {

    private Long id;
    private String name;
    private String issuer;
    private String credentialUrl;
    private LocalDateTime issueDate;
    private LocalDateTime expiryDate;
}