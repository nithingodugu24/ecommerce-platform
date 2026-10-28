package com.nithingodugu.ecommerce.authservice.security;
@org.springframework.stereotype.Component
public class HeaderAuthenticationFilter extends org.springframework.web.filter.OncePerRequestFilter {
 @org.springframework.beans.factory.annotation.Value("${security.internal-key}") private String internalKey;
 @Override protected void doFilterInternal(jakarta.servlet.http.HttpServletRequest request,jakarta.servlet.http.HttpServletResponse response,jakarta.servlet.FilterChain chain) throws java.io.IOException,jakarta.servlet.ServletException {
  String path=request.getRequestURI();
  if(path.startsWith("/actuator/health") || path.equals("/payments/webhook")) {chain.doFilter(request,response);return;}
  String supplied=request.getHeader("X-Internal-Key");
  if(path.equals("/actuator/prometheus") && request.getHeader("Authorization")!=null && request.getHeader("Authorization").startsWith("Bearer ")) supplied=request.getHeader("Authorization").substring(7);
  if(internalKey.isBlank() || supplied==null || !java.security.MessageDigest.isEqual(internalKey.getBytes(java.nio.charset.StandardCharsets.UTF_8),supplied.getBytes(java.nio.charset.StandardCharsets.UTF_8))){response.sendError(401);return;}
  String id=request.getHeader("X-USER-ID"),role=request.getHeader("X-USER-ROLE");
  if(id!=null && role!=null){
   java.util.UUID principal;
   try{principal=java.util.UUID.fromString(id);}catch(IllegalArgumentException ex){response.sendError(401);return;}
   var auth=new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(principal,null,java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_"+role)));
   org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(auth);
  }
  chain.doFilter(request,response);
 }
}
