package com.applyflow.job_service.dtos.response;

import java.util.List;

public record PagedResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean last
) {
    public static <T> PagedResponse<T> of(
            List<T> content,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {
        boolean isLast = totalPages == 0 || page >= totalPages - 1;
        return new PagedResponse<>(content, page, size, totalElements, totalPages, isLast);
    }
}