package com.enterprise.iam.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI iamOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Enterprise IAM API")
                        .version("1.0.0")
                        .description("Identity and access management: authentication, RBAC, multi-tenancy, "
                                + "access requests and audit logging. Use the Authorize button with an access token "
                                + "returned by POST /api/v1/auth/login."))
                .components(new Components().addSecuritySchemes("bearerAuth", new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}
