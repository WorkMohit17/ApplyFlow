package com.applyflow.profile_service.dtos.events;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.NoArgsConstructor;

@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class ResumeExtractionStartedEnvelope extends DomainEventEnvelopeDTO<ResumeExtractionStartedEventDTO> {
}