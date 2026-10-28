package com.nithingodugu.ecommerce.authservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

@org.springframework.boot.persistence.autoconfigure.EntityScan("com.nithingodugu.ecommerce.authservice")
@SpringBootApplication
@EnableMethodSecurity
public class AuthServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(AuthServiceApplication.class, args);
	}

}
