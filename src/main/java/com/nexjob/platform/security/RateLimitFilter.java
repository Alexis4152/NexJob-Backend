package com.nexjob.platform.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Limitador de tasa (Token Bucket por IP y grupo de ruta) para proteger endpoints publicos
 * criticos contra ataques de fuerza bruta y spam:
 * <ul>
 *   <li>Login y recuperacion de contrasena: 10 req / minuto por IP</li>
 *   <li>Registro y tickets publicos de soporte: 5 req / minuto por IP</li>
 *   <li>Analitica publica anonima: 60 req / minuto por IP</li>
 * </ul>
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private record Rule(String bucketName, int capacity, long windowMillis) {}

    private static final Rule AUTH_LOGIN_RULE = new Rule("auth-login", 10, 60_000L);
    private static final Rule AUTH_REGISTER_SUPPORT_RULE = new Rule("auth-register-support", 5, 60_000L);
    private static final Rule PUBLIC_ANALYTICS_RULE = new Rule("public-analytics", 60, 60_000L);
    private static final int MAX_TRACKED_KEYS = 10_000;

    private final ConcurrentHashMap<String, WindowCounter> buckets = new ConcurrentHashMap<>();
    private final AtomicInteger requestTick = new AtomicInteger();

    @Value("${app.security.rate-limit.enabled:true}")
    private boolean enabled = true;

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public void clearBuckets() {
        buckets.clear();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                     HttpServletResponse response,
                                     FilterChain filterChain) throws ServletException, IOException {
        if (!enabled || !"POST".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        Rule rule = matchRule(request.getRequestURI());
        if (rule == null) {
            filterChain.doFilter(request, response);
            return;
        }

        if (requestTick.incrementAndGet() % 500 == 0 && buckets.size() > MAX_TRACKED_KEYS) {
            evictExpired(System.currentTimeMillis());
        }

        String clientIp = extractClientIp(request);
        String key = rule.bucketName() + ":" + clientIp;
        long now = System.currentTimeMillis();

        WindowCounter counter = buckets.computeIfAbsent(key, k -> new WindowCounter(now, rule.windowMillis()));
        long retryAfterSeconds = counter.tryConsume(now, rule.capacity(), rule.windowMillis());
        if (retryAfterSeconds > 0) {
            response.setStatus(429);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
            response.getWriter().write(
                    "{\"success\":false,\"type\":\"https://nexjob.app/errors/rate-limit-exceeded\","
                            + "\"title\":\"Demasiadas solicitudes\",\"status\":429,"
                            + "\"message\":\"Has excedido el limite de intentos permitidos. Intenta nuevamente en "
                            + retryAfterSeconds + " segundos.\",\"detail\":\"Has excedido el limite de intentos permitidos.\"}");
            return;
        }

        filterChain.doFilter(request, response);
    }

    private static Rule matchRule(String uri) {
        if (uri == null) return null;
        if ("/api/auth/login".equals(uri)
                || "/api/auth/forgot-password".equals(uri)
                || "/api/auth/validate-reset-code".equals(uri)
                || "/api/auth/reset-password".equals(uri)) {
            return AUTH_LOGIN_RULE;
        }
        if ("/api/auth/register".equals(uri)
                || "/api/auth/register-provider".equals(uri)
                || "/api/support/tickets".equals(uri)) {
            return AUTH_REGISTER_SUPPORT_RULE;
        }
        if (uri.startsWith("/api/public/analytics/")) {
            return PUBLIC_ANALYTICS_RULE;
        }
        return null;
    }

    private static String extractClientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            int comma = xff.indexOf(',');
            return (comma > 0 ? xff.substring(0, comma) : xff).trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
    }

    private void evictExpired(long now) {
        buckets.entrySet().removeIf(entry -> entry.getValue().isExpired(now));
    }

    private static final class WindowCounter {
        private long windowStart;
        private int count;
        private final long windowMillis;

        private WindowCounter(long now, long windowMillis) {
            this.windowStart = now;
            this.windowMillis = windowMillis;
            this.count = 0;
        }

        synchronized long tryConsume(long now, int capacity, long window) {
            if (now - windowStart >= window) {
                windowStart = now;
                count = 0;
            }
            if (count >= capacity) {
                long remainingMs = Math.max(1000L, window - (now - windowStart));
                return (remainingMs + 999L) / 1000L;
            }
            count++;
            return 0L;
        }

        synchronized boolean isExpired(long now) {
            return now - windowStart >= windowMillis * 2;
        }
    }
}
