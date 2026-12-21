package com.applyflow.analytics_service.dtos.events.envelopes;

import com.applyflow.analytics_service.dtos.events.ApplicationSelectedEventDTO;
import com.applyflow.analytics_service.dtos.events.DomainEventEnvelopeDTO;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.NoArgsConstructor;

@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class ApplicationSelectedEnvelope extends DomainEventEnvelopeDTO<ApplicationSelectedEventDTO> {
}