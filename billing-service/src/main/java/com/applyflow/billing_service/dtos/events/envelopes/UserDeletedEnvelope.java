package com.applyflow.billing_service.dtos.events.envelopes;

import com.applyflow.billing_service.dtos.events.DomainEventEnvelopeDTO;
import com.applyflow.billing_service.dtos.events.UserDeletedEventDTO;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.NoArgsConstructor;

@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class UserDeletedEnvelope extends DomainEventEnvelopeDTO<UserDeletedEventDTO> {
}