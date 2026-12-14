package com.applyflow.profile_service.services;

import com.applyflow.profile_service.dtos.events.ResumeExtractionCompletedEventDTO;
import com.applyflow.profile_service.dtos.events.ResumeExtractionFailedEventDTO;
import com.applyflow.profile_service.dtos.events.ResumeExtractionStartedEventDTO;

public interface ProfileExtractionService {

    void processExtractionResult(ResumeExtractionCompletedEventDTO event, String topic);
    void processExtractionFailure(ResumeExtractionFailedEventDTO event, String topic);
    void processExtractionStarted(ResumeExtractionStartedEventDTO event, String topic);
}
