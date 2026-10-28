package com.nithingodugu.ecommerce.authservice.security;
@org.springframework.stereotype.Component
public class SessionOriginFilter extends org.springframework.web.filter.OncePerRequestFilter {
 @org.springframework.beans.factory.annotation.Value("${app.site-url:http://localhost:3000}") private String site;
 protected void doFilterInternal(jakarta.servlet.http.HttpServletRequest request,jakarta.servlet.http.HttpServletResponse response,jakarta.servlet.FilterChain chain) throws java.io.IOException,jakarta.servlet.ServletException {
  if(request.getMethod().equals("POST") && java.util.Set.of("/auth/login","/auth/refresh","/auth/logout").contains(request.getRequestURI()) && !site.equals(request.getHeader("Origin"))){response.sendError(403);return;}
  chain.doFilter(request,response);
 }
}
