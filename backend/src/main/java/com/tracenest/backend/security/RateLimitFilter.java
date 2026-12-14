
package com.tracenest.backend.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final int MAX_REQUESTS = 5;
    private static final long WINDOW_MS = 60_000;

    private final ConcurrentHashMap<String, RateLimitWindow> windows =
            new ConcurrentHashMap<>();

    private final AtomicInteger requestCounter = new AtomicInteger();

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {

        if (!HttpMethod.POST.matches(request.getMethod())) {
            return true;
        }

        String path = request.getServletPath();

        return !path.equals("/api/auth/login")
                && !path.equals("/api/auth/register");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        String clientIp = request.getRemoteAddr();
        String path = request.getServletPath();

        String key = clientIp + ":" + path;

        long now = System.currentTimeMillis();

        RateLimitWindow window = windows.compute(
                key,
                (ignored, existing) -> {

                    if (existing == null
                            || now - existing.windowStart >= WINDOW_MS) {

                        return new RateLimitWindow(now, 1);
                    }

                    existing.requestCount++;
                    return existing;
                }
        );

        if (requestCounter.incrementAndGet() % 100 == 0) {
            windows.entrySet().removeIf(entry ->
                    now - entry.getValue().windowStart >= WINDOW_MS
            );
        }

        if (window.requestCount > MAX_REQUESTS) {

            long elapsed = now - window.windowStart;

            long retryAfter = Math.max(
                    1,
                    (WINDOW_MS - elapsed + 999) / 1000
            );

            response.setStatus(
                   429
            );

            response.setContentType(MediaType.APPLICATION_JSON_VALUE);

            response.setHeader(
                    "Retry-After",
                    String.valueOf(retryAfter)
            );

            response.getWriter().write(
                    "{\"status\":429,\"error\":\"Too Many Requests\","
                            + "\"message\":\"Too many authentication "
                            + "attempts. Please try again later.\"}"
            );

            return;
        }

        filterChain.doFilter(request, response);
    }

    private static class RateLimitWindow {

        private final long windowStart;
        private int requestCount;

        private RateLimitWindow(long windowStart, int requestCount) {
            this.windowStart = windowStart;
            this.requestCount = requestCount;
        }
    }
}
