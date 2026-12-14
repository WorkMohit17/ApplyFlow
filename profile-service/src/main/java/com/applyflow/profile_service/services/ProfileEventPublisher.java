package com.applyflow.profile_service.services;

import com.applyflow.profile_service.dtos.events.ResumeExtractionRequestedEventDTO;

public interface ProfileEventPublisher {

    void publishResumeExtractionRequested(ResumeExtractionRequestedEventDTO payload, String correlationId);
}