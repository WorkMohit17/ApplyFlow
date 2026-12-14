package com.applyflow.profile_service.dtos.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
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
public class CertificationRequest {

    private Long id;

    @NotBlank(message = "Certification name is required")
    @Size(max = 200, message = "Certification name must not exceed 200 characters")
    private String name;

    @Size(max = 150, message = "Issuer must not exceed 150 characters")
    private String issuer;

    @Size(max = 512, message = "Credential URL must not exceed 512 characters")
    private String credentialUrl;

    private LocalDateTime issueDate;

    private LocalDateTime expiryDate;
}