package com.applyflow.analytics_service.dtos.response;

import com.applyflow.analytics_service.enums.ActivityReferenceType;
import com.applyflow.analytics_service.enums.ActivityType;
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
public class RecentActivityResponse {

    private Long id;
    private ActivityType activityType;
    private String title;
    private String companyName;
    private String description;
    private ActivityReferenceType referenceType;
    private Long referenceId;
    private LocalDateTime occurredAt;
}