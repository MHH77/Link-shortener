package org.mhh.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.security.*;
import io.swagger.v3.oas.models.responses.ApiResponse;
import org.springdoc.core.customizers.OpenApiCustomizer;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SwaggerConfig {

    @Bean
    OpenApiCustomizer accountContracts() {
        return api -> api.getPaths().forEach((path, item) -> item.readOperations().forEach(operation -> {
            if (!path.startsWith("/api/v1/")) return;
            var security = new SecurityRequirement();
            if (path.startsWith("/api/v1/workspaces")) {
                if (path.startsWith("/api/v1/workspaces/me")) {
                    security.addList("workspaceKey");
                    if (path.endsWith("/links/{code}")) security.addList("managementToken");
                } else {
                    security.addList("bearer");
                    if (path.endsWith("/claim")) security.addList("workspaceKey");
                    if (path.equals("/api/v1/workspaces") && operation == item.getPost())
                        operation.addSecurityItem(new SecurityRequirement());
                }
            }
            if ((path.equals("/api/v1/links") || path.equals("/api/v1/urls")) && operation == item.getPost())
                operation.addSecurityItem(new SecurityRequirement());
            if (path.equals("/api/v1/urls") || path.startsWith("/api/v1/links") && !path.endsWith("/verify")
                    || path.startsWith("/api/v1/dashboard") || path.contains("/users") || path.endsWith("/logout-all")) security.addList("bearer");
            if (path.startsWith("/api/v1/auth/")) security.addList("csrfGuard");
            if (path.endsWith("/refresh") || path.endsWith("/logout")) security.addList("refreshCookie");
            if (!security.isEmpty())
                operation.addSecurityItem(security);
            for (int status : new int[]{400,401,403,404,409,410,423,429}) {
                    operation.getResponses().putIfAbsent(Integer.toString(status), new ApiResponse()
                            .description(org.springframework.http.HttpStatus.valueOf(status).getReasonPhrase())
                            .content(new io.swagger.v3.oas.models.media.Content().addMediaType("application/json",
                                    new io.swagger.v3.oas.models.media.MediaType().schema(
                                            new io.swagger.v3.oas.models.media.Schema<>().$ref("#/components/schemas/ErrorResponse")))));
            }
        }));
    }

    @Bean
    public OpenAPI customOpenAPI() {
        return new OpenAPI()
                .components(new Components().schemas(io.swagger.v3.core.converter.ModelConverters.getInstance()
                        .read(org.mhh.exception.ErrorResponse.class))
                        .addSecuritySchemes("bearer", new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT"))
                        .addSecuritySchemes("workspaceKey", new SecurityScheme().type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER).name("X-Workspace-Key"))
                        .addSecuritySchemes("managementToken", new SecurityScheme().type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER).name("X-Management-Token"))
                        .addSecuritySchemes("csrfGuard", new SecurityScheme().type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER).name("X-CSRF-Guard").description("Send 1"))
                        .addSecuritySchemes("refreshCookie", new SecurityScheme().type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.COOKIE).name("refresh")))
                .info(new Info().title("Link Shortener API")
                        .version("1.0")
                        .description("Send X-CSRF-Guard: 1 for auth POSTs. Use bearer JWTs for account operations."));
    }
}
