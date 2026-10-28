package com.nithingodugu.ecommerce.authservice.config;
@org.springframework.context.annotation.Configuration
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name="app.seed.enabled",havingValue="true")
public class DemoSeed {
 @org.springframework.context.annotation.Bean org.springframework.boot.CommandLineRunner seedAdmin(com.nithingodugu.ecommerce.authservice.repository.UserRepository users,org.springframework.security.crypto.password.PasswordEncoder encoder,@org.springframework.beans.factory.annotation.Value("${app.seed.admin-password}") String password){return args->{
  if(password.length()<12)throw new IllegalArgumentException("Demo admin password must have at least 12 characters");
  if(!users.existsByEmail("admin@example.test"))users.save(new com.nithingodugu.ecommerce.authservice.domain.entity.User("admin@example.test",encoder.encode(password),com.nithingodugu.ecommerce.authservice.domain.enums.UserRole.ADMIN));
 };}
}
