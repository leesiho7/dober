package com.example.demo.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.time.Duration;
import java.util.List;

@Configuration
public class WebCorsConfig implements WebMvcConfigurer {

    private final AppProperties appProperties;
    private final AdminSecretInterceptor adminSecretInterceptor;

    public WebCorsConfig(AppProperties appProperties, AdminSecretInterceptor adminSecretInterceptor) {
        this.appProperties = appProperties;
        this.adminSecretInterceptor = adminSecretInterceptor;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        List<String> origins = appProperties.getCors().getAllowedOrigins().stream()
            .map(String::trim)
            .filter(origin -> !origin.isEmpty())
            .toList();
        if (origins.isEmpty()) {
            return; // no CORS_ALLOWED_ORIGINS configured: the API is only meant to be called by the server-side proxy
        }
        registry.addMapping("/api/**")
            .allowedOriginPatterns(origins.toArray(String[]::new))
            .allowedMethods("GET", "POST", "OPTIONS")
            .allowedHeaders("Content-Type", "X-View-Token")
            .maxAge(3600);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(adminSecretInterceptor)
            .addPathPatterns("/api/v1/accounts", "/api/v1/accounts/**", "/api/v1/seasons");
    }

    @Bean
    public RestClient.Builder exchangeRestClientBuilder() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(8));
        return RestClient.builder().requestFactory(factory);
    }
}
