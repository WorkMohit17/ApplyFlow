package com.applyflow.analytics_service.services;

import com.applyflow.analytics_service.dtos.request.DecrementApplicationSubmittedRequest;
import com.applyflow.analytics_service.dtos.request.DecrementSavedJobRequest;
import com.applyflow.analytics_service.dtos.response.UserAnalyticsSummaryResponse;

public interface InternalAnalyticsService {

    UserAnalyticsSummaryResponse decrementSavedJobs(DecrementSavedJobRequest request);
    UserAnalyticsSummaryResponse decrementApplicationsSubmitted(DecrementApplicationSubmittedRequest request);
}