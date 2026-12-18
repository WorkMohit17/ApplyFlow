package com.applyflow.job_service.advices;

import org.jspecify.annotations.NonNull;
import org.springframework.core.MethodParameter;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

import java.util.List;

@RestControllerAdvice
public class GlobalResponseHandler implements ResponseBodyAdvice<Object> {

    private static final List<String> EXCLUDED_PATH_PREFIXES = List.of(
            "/v3/api-docs",
            "/swagger-ui",
            "/actuator"
    );

    @Override
    public boolean supports(
            @NonNull MethodParameter returnType,
            @NonNull Class<? extends HttpMessageConverter<?>> converterType
    ) {
        if (StringHttpMessageConverter.class.isAssignableFrom(converterType)) {
            return false;
        }
        Class<?> paramType = returnType.getParameterType();
        return !Resource.class.isAssignableFrom(paramType)
                && !byte[].class.isAssignableFrom(paramType)
                && !APIResponse.class.isAssignableFrom(paramType);
    }

    @Override
    public Object beforeBodyWrite(
            Object body,
            @NonNull MethodParameter returnType,
            @NonNull MediaType selectedContentType,
            @NonNull Class<? extends HttpMessageConverter<?>> selectedConverterType,
            @NonNull ServerHttpRequest request,
            @NonNull ServerHttpResponse response
    ) {
        String path = request.getURI().getPath();
        if (EXCLUDED_PATH_PREFIXES.stream().anyMatch(path::contains)) {
            return body;
        }

        if (body == null
                || body instanceof APIResponse<?>
                || body instanceof Resource
                || body instanceof byte[]
                || body instanceof String
                || body instanceof ProblemDetail) {
            return body;
        }

        return new APIResponse<>(body);
    }
}