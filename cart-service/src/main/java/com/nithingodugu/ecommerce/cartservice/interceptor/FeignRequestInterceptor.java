package com.nithingodugu.ecommerce.cartservice.interceptor;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Component
public class FeignRequestInterceptor implements RequestInterceptor {

    @Override
    public void apply(RequestTemplate template) {
        String requestId = MDC.get("requestId");
        ServletRequestAttributes attrs =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();

        if (attrs != null) {
            HttpServletRequest request = attrs.getRequest();
            if (requestId == null || requestId.isBlank()) {
                requestId = request.getHeader("X-Request-ID");
            }

            String userId = request.getHeader("X-USER-ID");
            if (userId == null) {
                userId = request.getHeader("X-User-Id");
            }
            String role = request.getHeader("X-USER-ROLE");
            if (role == null) {
                role = request.getHeader("X-User-Role");
            }

            if (userId != null && !userId.isBlank()) {
                template.header("X-USER-ID", userId);
            }
            if (role != null && !role.isBlank()) {
                template.header("X-USER-ROLE", role);
            }
        }

        if (requestId != null && !requestId.isBlank()) {
            template.header("X-Request-ID", requestId);
        }
    }
}
