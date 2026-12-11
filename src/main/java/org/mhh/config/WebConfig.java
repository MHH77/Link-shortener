package org.mhh.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {
    private final WriteQuota writeQuota;
    private final String allowedOrigin;

    public WebConfig(WriteQuota writeQuota, @org.springframework.beans.factory.annotation.Value("${app.cors-origin:http://localhost:3000}") String allowedOrigin) {
        this.writeQuota = writeQuota;
        this.allowedOrigin = allowedOrigin;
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
        registry.addInterceptor(writeQuota).addPathPatterns("/api/v1/urls", "/api/v1/urls/*/reports", "/api/v1/workspaces");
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
                .exposedHeaders("X-Management-Token", "Retry-After")
                .allowedMethods("GET", "POST", "PATCH", "PUT", "DELETE", "OPTIONS");
    }

}
