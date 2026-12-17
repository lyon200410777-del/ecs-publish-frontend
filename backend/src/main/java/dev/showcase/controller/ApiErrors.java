package dev.showcase.controller;

import dev.showcase.service.ApiException;
import dev.showcase.vo.ApiResponse;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@RestControllerAdvice
public class ApiErrors {
    @ExceptionHandler(ApiException.class)
    ResponseEntity<ApiResponse<Void>> known(ApiException error) {
        return failure(error.status(), error.getMessage());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiResponse<Void>> conflict() {
        return failure(HttpStatus.CONFLICT, "Duplicate or invalid data");
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ApiResponse<Void>> database() {
        return failure(HttpStatus.SERVICE_UNAVAILABLE, "Database unavailable");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ApiResponse<Void>> oversized() {
        return failure(HttpStatus.PAYLOAD_TOO_LARGE, "File exceeds 5 MiB");
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MultipartException.class})
    ResponseEntity<ApiResponse<Void>> invalid() {
        return failure(HttpStatus.BAD_REQUEST, "Invalid request");
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse<Void>> other(Exception error) {
        // 框架异常可能带有原始入参、SQL 或堆栈，只返回固定的状态描述。
        if (error instanceof ErrorResponse response) {
            HttpStatus status = HttpStatus.valueOf(response.getStatusCode().value());
            return failure(status, status.getReasonPhrase());
        }
        return failure(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error");
    }

    private ResponseEntity<ApiResponse<Void>> failure(HttpStatus status, String message) {
        // 即使浏览器优先请求 HTML，接口错误也必须保持 JSON 契约。
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON)
                .body(ApiResponse.error(status.value(), message));
    }
}
