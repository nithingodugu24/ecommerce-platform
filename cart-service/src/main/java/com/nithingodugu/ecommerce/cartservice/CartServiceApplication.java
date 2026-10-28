package com.nithingodugu.ecommerce.cartservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

@org.springframework.boot.persistence.autoconfigure.EntityScan("com.nithingodugu.ecommerce.cartservice")
@SpringBootApplication
@EnableFeignClients
@EnableMethodSecurity
public class CartServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(CartServiceApplication.class, args);
    }

}
