package kh.edu.istad.iam.rest.dto.response;

import java.util.List;
import kh.edu.istad.iam.application.port.out.PageResult;

public record LogPageResponse<T>(List<T> content, long totalElements, int totalPages, int currentPage) {
    public static <T> LogPageResponse<T> from(PageResult<T> result) {
        return new LogPageResponse<>(result.content(), result.totalElements(), result.totalPages(), result.page());
    }
}
