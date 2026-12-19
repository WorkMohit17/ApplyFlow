package com.applyflow.analytics_service.services;

import com.applyflow.analytics_service.dtos.events.envelopes.ApplicationSelectedEnvelope;
import com.applyflow.analytics_service.dtos.events.envelopes.ApplicationSubmittedEnvelope;

public interface ApplicationAnalyticsService {

    void handleApplicationSelected(ApplicationSelectedEnvelope envelope, String topic);
    void handleApplicationSubmitted(ApplicationSubmittedEnvelope envelope, String topic);
}