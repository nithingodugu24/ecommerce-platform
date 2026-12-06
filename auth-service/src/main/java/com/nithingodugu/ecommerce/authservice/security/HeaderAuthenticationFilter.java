package com.nithingodugu.ecommerce.authservice.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.UUID;

@Component
public class HeaderAuthenticationFilter extends OncePerRequestFilter {

    @Value("${security.internal-key}")
    private String internalKey;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain
    ) throws IOException, ServletException {
        String path = resolvePath(request);
        if (path.startsWith("/actuator/health")) {
            chain.doFilter(request, response);
            return;
        }

        String supplied = request.getHeader("X-Internal-Key");
        String authHeader = request.getHeader("Authorization");
        if (path.equals("/actuator/prometheus") && authHeader != null && authHeader.startsWith("Bearer ")) {
            supplied = authHeader.substring(7);
        }

        if (internalKey == null || internalKey.isBlank() || supplied == null
                || !MessageDigest.isEqual(
                        internalKey.getBytes(StandardCharsets.UTF_8),
                        supplied.getBytes(StandardCharsets.UTF_8))) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Unauthorized caller");
            return;
        }

        String id = request.getHeader("X-USER-ID");
        String role = request.getHeader("X-USER-ROLE");
        if (id != null && !id.isBlank() && role != null && !role.isBlank()) {
            UUID principal;
            try {
                principal = UUID.fromString(id.trim());
            } catch (IllegalArgumentException ex) {
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Invalid user identifier");
                return;
            }
            String normalizedRole = role.startsWith("ROLE_") ? role : "ROLE_" + role;
            UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                    principal,
                    null,
                    List.of(new SimpleGrantedAuthority(normalizedRole))
            );
            SecurityContextHolder.getContext().setAuthentication(auth);
        }

        chain.doFilter(request, response);
    }

    private String resolvePath(HttpServletRequest request) {
        String path = request.getServletPath();
        if (path == null || path.isEmpty()) {
            path = request.getRequestURI();
        }
        return path == null ? "" : path;
    }
}
