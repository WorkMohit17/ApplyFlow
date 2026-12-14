package com.applyflow.profile_service.services.impl;

import com.applyflow.profile_service.dtos.events.ResumeExtractionRequestedEventDTO;
import com.applyflow.profile_service.exceptions.BadRequestException;
import com.applyflow.profile_service.kafka.producer.ResumeProcessingProducer;
import com.applyflow.profile_service.services.ProfileEventPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ProfileEventPublisherImpl implements ProfileEventPublisher {

    private final ResumeProcessingProducer resumeProcessingProducer;

    @Override
    public void publishResumeExtractionRequested(ResumeExtractionRequestedEventDTO payload, String correlationId) {
        if (payload == null) {
            throw new BadRequestException("ResumeExtractionRequestedEventDTO payload must not be null.");
        }
        resumeProcessingProducer.sendExtractionRequested(payload, correlationId);
    }
}