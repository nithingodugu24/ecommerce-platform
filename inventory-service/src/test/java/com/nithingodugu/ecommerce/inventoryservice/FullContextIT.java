package com.nithingodugu.ecommerce.inventoryservice;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
@org.springframework.boot.test.context.SpringBootTest(classes=InventoryServiceApplication.class,webEnvironment=org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"eureka.client.enabled=false","spring.cloud.discovery.enabled=false","spring.kafka.listener.auto-startup=false","app.scheduling.enabled=false","management.tracing.enabled=false","spring.cache.type=simple","security.internal-key=test-key","jwt.secret=dGVzdC10ZXN0LXRlc3QtdGVzdC10ZXN0LXRlc3QtdGVzdC10ZXN0","app.site-url=http://localhost:3000"})
class FullContextIT {
 @org.springframework.test.context.DynamicPropertySource static void database(org.springframework.test.context.DynamicPropertyRegistry r){InventoryIT.database(r);}
 @org.springframework.beans.factory.annotation.Value("${local.server.port}") int port;
 @Test void healthIsReachableButForgedRequestsAreRejected() throws Exception {
  var client=java.net.http.HttpClient.newHttpClient();
  var denied=client.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://localhost:"+port+"/users/me")).header("X-USER-ID","forged").header("X-USER-ROLE","ADMIN").GET().build(),java.net.http.HttpResponse.BodyHandlers.ofString());assertEquals(401,denied.statusCode());
  var health=client.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://localhost:"+port+"/actuator/health/liveness")).GET().build(),java.net.http.HttpResponse.BodyHandlers.ofString());assertEquals(200,health.statusCode());
 }
}
