package com.nithingodugu.ecommerce.productservice;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
@org.springframework.test.context.ActiveProfiles("schema-test")
@org.springframework.boot.test.context.SpringBootTest(classes=SchemaIT.Config.class,webEnvironment=org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE,properties={"eureka.client.enabled=false","spring.cloud.discovery.enabled=false","spring.jpa.hibernate.ddl-auto=validate","spring.sql.init.mode=never","management.tracing.enabled=false"})
class SchemaIT {
 @org.springframework.context.annotation.Configuration
 @org.springframework.context.annotation.Profile("schema-test")
 @org.springframework.boot.autoconfigure.EnableAutoConfiguration
 @org.springframework.boot.persistence.autoconfigure.EntityScan({"com.nithingodugu.ecommerce.productservice.domain.entity","com.nithingodugu.ecommerce.productservice.outbox.entity"})
 @org.springframework.data.jpa.repository.config.EnableJpaRepositories("com.nithingodugu.ecommerce.productservice.repository")

 static class Config {  }
 static org.testcontainers.containers.PostgreSQLContainer<?> database;
 @org.springframework.test.context.DynamicPropertySource
 static void database(org.springframework.test.context.DynamicPropertyRegistry registry){
  String url=System.getenv("TEST_DATABASE_URL");
  if(url==null){database=new org.testcontainers.containers.PostgreSQLContainer<>("postgres:16.10");database.start();url=database.getJdbcUrl();registry.add("spring.datasource.username",database::getUsername);registry.add("spring.datasource.password",database::getPassword);}
  else{url=url.substring(0,url.lastIndexOf('/')+1)+"product_service_test";registry.add("spring.datasource.username",()->"ecommerce");registry.add("spring.datasource.password",()->"");}
  String jdbcUrl=url;registry.add("spring.datasource.url",()->jdbcUrl);
 }
 @org.springframework.beans.factory.annotation.Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
 @Test void migrationsMatchTheEntityModel(){assertTrue(jdbc.queryForObject("select count(*) from flyway_schema_history where success=true",Integer.class)>0);}

}
