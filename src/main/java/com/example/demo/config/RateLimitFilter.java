package com.example.demo.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-IP fixed-window rate limit on the abuse-prone POST endpoints (signup, login, participation).
 * <p>
 * Behind Vercel every request reaches this service from the proxy's address, so the Next.js routes forward the
 * visitor's IP in X-Client-IP together with the shared X-Proxy-Secret; the IP header is trusted only with a valid
 * secret. Otherwise the last X-Forwarded-For entry (appended by the platform edge, not by the client) or the
 * socket address is used. State is in memory, so it resets on restart and is per instance.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final int MAX_TRACKED_KEYS = 20_000;

    private record Window(long startedAtMillis, int count) {
    }

    private final AppProperties appProperties;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public RateLimitFilter(AppProperties appProperties) {
        this.appProperties = appProperties;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
        int limit = limitFor(request);
        if (limit > 0) {
            long windowMillis = appProperties.getRateLimit().getWindowSeconds() * 1000L;
            String key = request.getRequestURI() + "|" + clientIp(request);
            long now = Instant.now().toEpochMilli();
            if (windows.size() > MAX_TRACKED_KEYS) {
                windows.entrySet().removeIf(entry -> now - entry.getValue().startedAtMillis() >= windowMillis);
            }
            Window window = windows.merge(key, new Window(now, 1), (old, ignored) ->
                now - old.startedAtMillis() >= windowMillis ? new Window(now, 1) : new Window(old.startedAtMillis(), old.count() + 1));
            if (window.count() > limit) {
                long retryAfter = Math.max(1, (window.startedAtMillis() + windowMillis - now) / 1000);
                response.setStatus(429);
                response.setHeader("Retry-After", String.valueOf(retryAfter));
                response.setContentType("application/json;charset=UTF-8");
                response.getWriter().write(
                    "{\"status\":429,\"error\":\"Too Many Requests\",\"message\":\"요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.\"}");
                return;
            }
        }
        chain.doFilter(request, response);
    }

    /** Limit for this request, or 0 when the endpoint is not rate limited. */
    private int limitFor(HttpServletRequest request) {
        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            return 0;
        }
        AppProperties.RateLimit config = appProperties.getRateLimit();
        return switch (request.getRequestURI()) {
            case "/api/v1/users" -> config.getSignupMax();
            case "/api/v1/users/login" -> config.getLoginMax();
            case "/api/v1/participations" -> config.getParticipateMax();
            default -> 0;
        };
    }

    String clientIp(HttpServletRequest request) {
        String secret = appProperties.getProxy().getSharedSecret();
        String providedSecret = request.getHeader("X-Proxy-Secret");
        String forwardedClient = request.getHeader("X-Client-IP");
        if (secret != null && !secret.isBlank() && providedSecret != null
            && MessageDigest.isEqual(secret.getBytes(StandardCharsets.UTF_8), providedSecret.getBytes(StandardCharsets.UTF_8))
            && forwardedClient != null && !forwardedClient.isBlank()) {
            return truncate(forwardedClient.trim());
        }
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            String[] hops = forwardedFor.split(",");
            return truncate(hops[hops.length - 1].trim());
        }
        return request.getRemoteAddr();
    }

    private static String truncate(String value) {
        return value.length() > 64 ? value.substring(0, 64) : value;
    }
}
