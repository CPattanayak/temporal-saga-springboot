package com.example.gateway.model;



import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class TokenRequest {

    @NotBlank
    @Schema(example = "demo")
    private String username;

    @NotBlank
    @Schema(example = "demo123")
    private String password;
}

