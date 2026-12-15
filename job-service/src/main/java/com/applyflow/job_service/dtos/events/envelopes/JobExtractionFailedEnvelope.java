package com.applyflow.job_service.dtos.events.envelopes;

import com.applyflow.job_service.dtos.events.DomainEventEnvelopeDTO;
import com.applyflow.job_service.dtos.events.JobExtractionFailedEventDTO;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.NoArgsConstructor;

@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class JobExtractionFailedEnvelope extends DomainEventEnvelopeDTO<JobExtractionFailedEventDTO> {
}