package com.example.gateway.controller;

import com.example.gateway.model.ApiResponse;
import com.example.gateway.model.TokenRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/**
 * Convenience endpoint (NOT part of the CRUD resource) that lets a caller
 * generate a JWT directly from Keycloak using the Resource Owner Password
 * Credentials grant, so the token can be pasted into Swagger UI's
 * "Authorize" dialog without leaving the browser.
 *
 * Intended for local development / demos only - the password grant should
 * not be used against a production Keycloak instance.
 */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Auth", description = "Generate a JWT from Keycloak for use in Swagger's Authorize button")
public class AuthController {

    private final RestTemplate restTemplate = new RestTemplate();

    @Value("${keycloak.token-uri}")
    private String tokenUri;

    @Value("${keycloak.client-id}")
    private String clientId;

    @Value("${keycloak.client-secret}")
    private String clientSecret;

    @PostMapping("/token")
    @Operation(
            summary = "Generate a JWT access token",
            description = "Exchanges a Keycloak username/password for an access token "
                    + "(Resource Owner Password Credentials grant). Copy the returned "
                    + "access_token into Swagger's Authorize dialog as 'Bearer <token>'."
    )
    public ResponseEntity<ApiResponse<Map<String, Object>>> generateToken(@Valid @RequestBody TokenRequest request) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "password");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("username", request.getUsername());
        form.add("password", request.getPassword());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        HttpEntity<MultiValueMap<String, String>> entity = new HttpEntity<>(form, headers);

        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> body = restTemplate.postForObject(tokenUri, entity, Map.class);
            return ResponseEntity.ok(ApiResponse.success(body, "Token generated"));
        } catch (RestClientException ex) {
            return ResponseEntity.status(401)
                    .body(ApiResponse.error("Failed to obtain token from Keycloak: " + ex.getMessage()));
        }
    }
}

