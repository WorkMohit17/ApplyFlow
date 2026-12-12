package com.applyflow.identity_service.dtos;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class AccountDeletionResponse {
    private Long userId;
    private String status;
    private boolean alreadyDeleted;
    private LocalDateTime deletedAt;
}
