package com.example.gateway.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Contact;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

/**
 * Registers a "bearerAuth" security scheme so Swagger UI shows an
 * "Authorize" button accepting a JWT. Pair this with the /api/v1/auth/token
 * endpoint (AuthController) to fetch a token straight from Keycloak
 * without leaving the Swagger page.
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "Spring Boot + Vert.x Product API",
                version = "1.0.0",
                description = "Reactive CRUD API backed by the Vert.x reactive Postgres client, "
                        + "secured with Keycloak (OAuth2/JWT).",
                contact = @Contact(name = "Sample Project")
        )
)
@SecurityScheme(
        name = "bearerAuth",
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT"
)
public class OpenApiConfig {
}

