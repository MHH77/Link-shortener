package org.mhh.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {
    private final WriteQuota writeQuota;
    private final String allowedOrigin;
    @org.springframework.beans.factory.annotation.Value("${AUTH_PER_MINUTE:20}")
    private int authLimit;

    public WebConfig(WriteQuota writeQuota, @org.springframework.beans.factory.annotation.Value("${app.cors-origin:http://localhost:4200}") String allowedOrigin) {
        this.writeQuota = writeQuota;
        this.allowedOrigin = allowedOrigin;
        if (allowedOrigin.contains("*") || allowedOrigin.contains(","))
            throw new IllegalArgumentException("Configure one exact frontend origin");
    }

    @Override
    public void addInterceptors(org.springframework.web.servlet.config.annotation.InterceptorRegistry registry) {
        registry.addInterceptor(new org.springframework.web.servlet.HandlerInterceptor() {
            @Override
            public boolean preHandle(jakarta.servlet.http.HttpServletRequest request,
                                     jakarta.servlet.http.HttpServletResponse response, Object handler) {
                response.setHeader("Cache-Control", "no-store");
                return true;
            }
        }).addPathPatterns("/api/v1/**", "/{code}");
        registry.addInterceptor(new CredentialPolicy()).addPathPatterns("/api/v1/**");
        registry.addInterceptor(writeQuota).addPathPatterns("/api/v1/links", "/api/v1/links/*", "/api/v1/links/*/verify", "/api/v1/urls", "/api/v1/urls/*/reports", "/api/v1/workspaces",
                "/api/v1/workspaces/claim", "/api/v1/workspaces/*/links");
        registry.addInterceptor(new WriteQuota(authLimit)).addPathPatterns("/api/v1/auth/**", "/api/v1/users/me/password");
    }

    @Override
    public void addViewControllers(org.springframework.web.servlet.config.annotation.ViewControllerRegistry registry) {
        registry.addViewController("/").setViewName("forward:/site/index.html");
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        if (allowedOrigin.isBlank()) return;
        registry.addMapping("/api/**")
                .allowedOrigins(allowedOrigin)
                .allowCredentials(true)
                .exposedHeaders("X-Management-Token", "Retry-After")
                .allowedMethods("GET", "POST", "PATCH", "PUT", "DELETE", "OPTIONS");
    }

}
