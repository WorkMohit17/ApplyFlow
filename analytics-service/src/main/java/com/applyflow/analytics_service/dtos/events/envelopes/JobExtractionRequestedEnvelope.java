package com.applyflow.analytics_service.dtos.events.envelopes;

import com.applyflow.analytics_service.dtos.events.DomainEventEnvelopeDTO;
import com.applyflow.analytics_service.dtos.events.JobExtractionRequestedEventDTO;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.NoArgsConstructor;

@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class JobExtractionRequestedEnvelope extends DomainEventEnvelopeDTO<JobExtractionRequestedEventDTO> {
}