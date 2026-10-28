package com.nithingodugu.ecommerce.authservice;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
@org.springframework.boot.test.context.SpringBootTest(classes=AuthServiceApplication.class,webEnvironment=org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"eureka.client.enabled=false","spring.cloud.discovery.enabled=false","spring.kafka.listener.auto-startup=false","app.scheduling.enabled=false","management.tracing.enabled=false","spring.cache.type=simple","security.internal-key=test-key","jwt.secret=dGVzdC10ZXN0LXRlc3QtdGVzdC10ZXN0LXRlc3QtdGVzdC10ZXN0","app.site-url=http://localhost:3000"})
class FullContextIT {
 @org.springframework.test.context.DynamicPropertySource static void database(org.springframework.test.context.DynamicPropertyRegistry r){SchemaIT.database(r);}
 @org.springframework.beans.factory.annotation.Value("${local.server.port}") int port;
 @Test void healthIsReachableButForgedRequestsAreRejected() throws Exception {
  var client=java.net.http.HttpClient.newHttpClient();
  var denied=client.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://localhost:"+port+"/users/me")).header("X-USER-ID","forged").header("X-USER-ROLE","ADMIN").GET().build(),java.net.http.HttpResponse.BodyHandlers.ofString());assertEquals(401,denied.statusCode());
  var health=client.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://localhost:"+port+"/actuator/health/liveness")).GET().build(),java.net.http.HttpResponse.BodyHandlers.ofString());assertEquals(200,health.statusCode());
 }

 @Test void loginRotationLogoutAndOriginChecks() throws Exception {
  var client=java.net.http.HttpClient.newHttpClient();String email="session-"+java.util.UUID.randomUUID()+"@example.test";
  String body="{\"email\":\""+email+"\",\"password\":\"correct-horse-battery\"}";
  var register=client.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://localhost:"+port+"/auth/register")).header("X-Internal-Key","test-key").header("Content-Type","application/json").POST(java.net.http.HttpRequest.BodyPublishers.ofString(body)).build(),java.net.http.HttpResponse.BodyHandlers.ofString());assertEquals(201,register.statusCode());
  var login=client.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://localhost:"+port+"/auth/login")).header("X-Internal-Key","test-key").header("Origin","http://localhost:3000").header("Content-Type","application/json").POST(java.net.http.HttpRequest.BodyPublishers.ofString(body)).build(),java.net.http.HttpResponse.BodyHandlers.ofString());assertEquals(200,login.statusCode());
  String oldCookie=login.headers().firstValue("set-cookie").orElseThrow().split(";",2)[0];
  var refreshed=sessionPost(client,"refresh",oldCookie,"http://localhost:3000");assertEquals(200,refreshed.statusCode());String rotated=refreshed.headers().firstValue("set-cookie").orElseThrow().split(";",2)[0];assertNotEquals(oldCookie,rotated);
  assertEquals(401,sessionPost(client,"refresh",oldCookie,"http://localhost:3000").statusCode());
  assertEquals(403,sessionPost(client,"refresh",rotated,"https://attacker.invalid").statusCode());
  assertEquals(204,sessionPost(client,"logout",rotated,"http://localhost:3000").statusCode());
  assertEquals(401,sessionPost(client,"refresh",rotated,"http://localhost:3000").statusCode());
 }
 java.net.http.HttpResponse<String> sessionPost(java.net.http.HttpClient client,String path,String cookie,String origin) throws Exception {
  return client.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://localhost:"+port+"/auth/"+path)).header("X-Internal-Key","test-key").header("Origin",origin).header("Cookie",cookie).POST(java.net.http.HttpRequest.BodyPublishers.noBody()).build(),java.net.http.HttpResponse.BodyHandlers.ofString());
 }
}
