package com.applyflow.identity_service.advices;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;
import org.springframework.http.HttpStatus;

import java.util.List;

@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class APIError {

    private HttpStatus status;

    private String message;

    private List<String> subErrors;
}