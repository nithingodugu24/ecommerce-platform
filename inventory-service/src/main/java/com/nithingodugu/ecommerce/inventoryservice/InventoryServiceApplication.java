package com.nithingodugu.ecommerce.inventoryservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

@org.springframework.boot.persistence.autoconfigure.EntityScan("com.nithingodugu.ecommerce.inventoryservice")
@SpringBootApplication
@EnableKafka
@EnableMethodSecurity
public class InventoryServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(InventoryServiceApplication.class, args);
    }

}
