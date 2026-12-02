package com.example.demo.config;

import com.example.demo.service.exception.ForbiddenException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Guards admin-only endpoints (season creation, account lookups, manual sync). They are reachable only with the
 * X-Admin-Secret header matching ADMIN_SECRET_KEY; when that variable is unset the endpoints stay closed.
 */
@Component
public class AdminSecretInterceptor implements HandlerInterceptor {

    static final String HEADER = "X-Admin-Secret";
    private static final String SEASONS_PATH = "/api/v1/seasons";

    private final AppProperties appProperties;

    public AdminSecretInterceptor(AppProperties appProperties) {
        this.appProperties = appProperties;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        // Reading seasons stays public; only creating one is an admin action.
        if (SEASONS_PATH.equals(request.getRequestURI()) && !"POST".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String configured = appProperties.getAdmin().getSecretKey();
        String provided = request.getHeader(HEADER);
        if (configured == null || configured.isBlank() || provided == null
            || !MessageDigest.isEqual(
                configured.getBytes(StandardCharsets.UTF_8), provided.getBytes(StandardCharsets.UTF_8))) {
            throw new ForbiddenException("관리자 전용 API입니다.");
        }
        return true;
    }
}
