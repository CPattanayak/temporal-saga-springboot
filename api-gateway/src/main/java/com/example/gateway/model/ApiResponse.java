package com.example.gateway.model;


import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/**
 * Uniform "compatibility" envelope returned by every REST endpoint,
 * regardless of whether the underlying data came back via a Vert.x
 * Future (converted to CompletableFuture) or a plain synchronous call.
 * Keeping one consistent response shape is what makes the two worlds
 * (Spring MVC controllers + Vert.x reactive repository) compatible
 * from the client's point of view.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiResponse<T> {
    private boolean success;
    private String message;
    private T data;
    @Builder.Default
    private Instant timestamp = Instant.now();
    @Builder.Default
    private String traceId = UUID.randomUUID().toString();

    public static <T> ApiResponse<T> success(T data, String message) {
        return ApiResponse.<T>builder()
                .success(true)
                .message(message)
                .data(data)
                .build();
    }

    public static <T> ApiResponse<T> error(String message) {
        return ApiResponse.<T>builder()
                .success(false)
                .message(message)
                .build();
    }
}

