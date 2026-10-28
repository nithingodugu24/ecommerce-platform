package com.nithingodugu.ecommerce.paymentservice.exceptions;
@org.springframework.web.bind.annotation.RestControllerAdvice
public class GlobalExceptionHandler {
 @org.springframework.web.bind.annotation.ExceptionHandler({IllegalArgumentException.class,org.springframework.web.bind.MethodArgumentNotValidException.class})
 public org.springframework.http.ResponseEntity<?> invalid(Exception ex){return org.springframework.http.ResponseEntity.badRequest().body(java.util.Map.of("status",400,"message","Invalid request"));}
 @org.springframework.web.bind.annotation.ExceptionHandler({IllegalStateException.class,org.springframework.dao.OptimisticLockingFailureException.class})
 public org.springframework.http.ResponseEntity<?> conflict(Exception ex){return org.springframework.http.ResponseEntity.status(409).body(java.util.Map.of("status",409,"message","Request conflicts with current state"));}
 @org.springframework.web.bind.annotation.ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
 public org.springframework.http.ResponseEntity<?> forbidden(Exception ex){return org.springframework.http.ResponseEntity.status(403).body(java.util.Map.of("status",403,"message","Access denied"));}
 @org.springframework.web.bind.annotation.ExceptionHandler(Exception.class)
 public org.springframework.http.ResponseEntity<?> error(Exception ex){return org.springframework.http.ResponseEntity.internalServerError().body(java.util.Map.of("status",500,"message","Unexpected service error"));}
}
