package com.nithingodugu.ecommerce.authservice.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class SessionOriginFilter extends OncePerRequestFilter {

    private static final Set<String> COOKIE_ENDPOINTS = Set.of("/auth/refresh", "/auth/logout");

    private final Set<String> allowedOrigins;

    public SessionOriginFilter(@Value("${app.site-url:http://localhost:3000}") String siteUrl) {
        this.allowedOrigins = Arrays.stream(siteUrl.split(","))
                .map(String::trim)
                .map(s -> s.endsWith("/") ? s.substring(0, s.length() - 1) : s)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toSet());
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain
    ) throws IOException, ServletException {
        if ("POST".equalsIgnoreCase(request.getMethod())) {
            String path = normalizePath(request);
            String origin = request.getHeader("Origin");

            if (COOKIE_ENDPOINTS.contains(path)) {
                if (origin == null || !isAllowedOrigin(origin)) {
                    response.sendError(HttpServletResponse.SC_FORBIDDEN, "Invalid request origin");
                    return;
                }
            } else if ("/auth/login".equals(path) && origin != null && !origin.isBlank() && !isAllowedOrigin(origin)) {
                response.sendError(HttpServletResponse.SC_FORBIDDEN, "Invalid request origin");
                return;
            }
        }

        chain.doFilter(request, response);
    }

    private boolean isAllowedOrigin(String origin) {
        String normalized = origin.endsWith("/") ? origin.substring(0, origin.length() - 1) : origin;
        return allowedOrigins.contains(normalized);
    }

    private String normalizePath(HttpServletRequest request) {
        String path = request.getServletPath();
        if (path == null || path.isEmpty()) {
            path = request.getRequestURI();
        }
        int semicolon = path.indexOf(';');
        if (semicolon >= 0) {
            path = path.substring(0, semicolon);
        }
        return path;
    }
}
