package com.cie.attainment.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI metadata for the Member 1 API surface.
 *
 * <p>The contract is provisional until the team approves {@code docs/api/openapi.yaml}.</p>
 */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI cieAttainmentOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("CIE & CO Attainment Management Platform API")
                        .version("v1")
                        .description("""
                                Foundation and security APIs owned by Member 1.
                                PROVISIONAL: the contract is not final until the OpenAPI file is approved.
                                """))
                .components(new Components()
                        .addSecuritySchemes("bearerAuth", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}
