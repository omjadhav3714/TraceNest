
package com.tracenest.backend.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;

import io.swagger.v3.oas.models.security.SecurityRequirement;

import org.springdoc.core.customizers.OpenApiCustomizer;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "TraceNest API",
                version = "1.0.0",
                description = """
                        TraceNest is an API monitoring, webhook debugging,
                        and API testing platform.

                        This documentation describes the available
                        TraceNest backend REST APIs.
                        """
        )
)
@SecurityScheme(
        name = "Bearer Authentication",
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT",
        description = "Enter your JWT access token."
)
public class OpenApiConfig {

    @Bean
    public OpenApiCustomizer openApiCustomizer() {

        return openApi -> {

            if (openApi.getPaths() == null) {
                return;
            }

            openApi.getPaths().forEach((path, pathItem) -> {

                pathItem.readOperationsMap().forEach((method, operation) -> {

                    // Public registration and login endpoints
                    boolean publicAuthEndpoint =
                            path.equals("/api/auth/register")
                            || path.equals("/api/auth/login");

                    // Public webhook receiver methods
                    boolean publicWebhookEndpoint =
                            path.startsWith("/api/webhooks/")
                            && (
                                method == io.swagger.v3.oas.models.PathItem.HttpMethod.POST
                                || method == io.swagger.v3.oas.models.PathItem.HttpMethod.PUT
                                || method == io.swagger.v3.oas.models.PathItem.HttpMethod.PATCH
                            );

                    if (!publicAuthEndpoint && !publicWebhookEndpoint) {
                        operation.addSecurityItem(
                                new SecurityRequirement()
                                        .addList("Bearer Authentication")
                        );
                    }
                });
            });
        };
    }
}
