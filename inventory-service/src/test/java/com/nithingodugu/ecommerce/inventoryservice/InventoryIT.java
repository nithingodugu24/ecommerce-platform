package com.nithingodugu.ecommerce.inventoryservice;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import com.nithingodugu.ecommerce.inventoryservice.service.InventoryService;
import com.nithingodugu.ecommerce.inventoryservice.service.impl.InventoryServiceImpl;
import com.nithingodugu.ecommerce.inventoryservice.config.TransactionLocks;
import com.nithingodugu.ecommerce.common.contract.inventory.*;
import com.nithingodugu.ecommerce.common.event.OrderCancelledEvent;
import org.springframework.boot.test.context.SpringBootTest;
@org.springframework.test.context.ActiveProfiles("schema-test")
@SpringBootTest(classes=InventoryIT.Config.class,webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={"eureka.client.enabled=false","spring.cloud.discovery.enabled=false","spring.jpa.hibernate.ddl-auto=validate","spring.sql.init.mode=never","management.tracing.enabled=false"})
class InventoryIT {
 @org.springframework.context.annotation.Configuration
 @org.springframework.context.annotation.Profile("schema-test")
 @org.springframework.boot.autoconfigure.EnableAutoConfiguration
 @org.springframework.boot.persistence.autoconfigure.EntityScan("com.nithingodugu.ecommerce.inventoryservice.domain.entity")
 @org.springframework.data.jpa.repository.config.EnableJpaRepositories("com.nithingodugu.ecommerce.inventoryservice.repository")
 @org.springframework.context.annotation.Import({InventoryServiceImpl.class,TransactionLocks.class})
 static class Config {}
 static org.testcontainers.containers.PostgreSQLContainer<?> database;
 @org.springframework.test.context.DynamicPropertySource
 static void database(org.springframework.test.context.DynamicPropertyRegistry registry){
  String url=System.getenv("TEST_DATABASE_URL");
  if(url==null){database=new org.testcontainers.containers.PostgreSQLContainer<>("postgres:16.10");database.start();url=database.getJdbcUrl();registry.add("spring.datasource.username",database::getUsername);registry.add("spring.datasource.password",database::getPassword);}
  else{registry.add("spring.datasource.username",()->"ecommerce");registry.add("spring.datasource.password",()->"");}
  String jdbcUrl=url;registry.add("spring.datasource.url",()->jdbcUrl);
 }
 @org.springframework.beans.factory.annotation.Autowired InventoryService service;
 @org.springframework.beans.factory.annotation.Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
 @BeforeEach void clean(){jdbc.execute("truncate reservation_items, inventory_reservations, inventory restart identity cascade");jdbc.update("insert into inventory(product_id,available_quantity,reserved_quantity,status,version) values ('A',5,0,'ACTIVE',0),('B',0,0,'ACTIVE',0)");}
 InventoryReservationRequest request(String id,String product,int qty){return new InventoryReservationRequest(id,java.util.List.of(new InventoryReservationItem(product,qty)));}
 @Test void multiItemFailureRollsBackEveryStockChange(){
  assertThrows(IllegalStateException.class,()->service.reservation(new InventoryReservationRequest("bad",java.util.List.of(new InventoryReservationItem("A",2),new InventoryReservationItem("B",1)))));
  assertEquals(5,service.getInventory("A").availableQuantity());assertEquals(0,jdbc.queryForObject("select count(*) from inventory_reservations",Integer.class));
 }
 @Test void retriesAndCancellationHaveOneEffect(){
  service.reservation(request("same","A",2));service.reservation(request("same","A",2));assertEquals(3,service.getInventory("A").availableQuantity());
  var event=new OrderCancelledEvent();event.setOrderId("same");service.processOrderCancelled(event);service.processOrderCancelled(event);
  assertEquals(5,service.getInventory("A").availableQuantity());assertEquals(0,service.getInventory("A").reservedQuantity());
  assertThrows(IllegalStateException.class,()->service.reservation(request("same","A",3)));
 }
 @Test void competingBuyersCannotOversell() throws Exception {
  var pool=java.util.concurrent.Executors.newFixedThreadPool(10);
  try{var tasks=new java.util.ArrayList<java.util.concurrent.Callable<Boolean>>();for(int i=0;i<20;i++){String id="buyer-"+i;tasks.add(()->{try{service.reservation(request(id,"A",1));return true;}catch(IllegalStateException ex){return false;}});}
   int successes=0;for(var result:pool.invokeAll(tasks))if(result.get())successes++;assertEquals(5,successes);assertEquals(0,service.getInventory("A").availableQuantity());assertEquals(5,service.getInventory("A").reservedQuantity());
  }finally{pool.shutdownNow();}
 }
 @Test void duplicateCancellationUnderConcurrencyReleasesOnce() throws Exception {
  service.reservation(request("cancel","A",3));var event=new OrderCancelledEvent();event.setOrderId("cancel");var pool=java.util.concurrent.Executors.newFixedThreadPool(8);
  try{var tasks=new java.util.ArrayList<java.util.concurrent.Callable<Void>>();for(int i=0;i<16;i++)tasks.add(()->{service.processOrderCancelled(event);return null;});for(var result:pool.invokeAll(tasks))result.get();}
  finally{pool.shutdownNow();}
  assertEquals(5,service.getInventory("A").availableQuantity());assertEquals(0,service.getInventory("A").reservedQuantity());
 }
 @Test void cancellationTombstoneRejectsDelayedReservation(){var e=new OrderCancelledEvent();e.setOrderId("late");service.processOrderCancelled(e);assertThrows(IllegalStateException.class,()->service.reservation(request("late","A",1)));}

 @Test void productDeactivationDoesNotOverwriteAConcurrentReservation() throws Exception {
  var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
  try{
   var reserve=pool.submit(()->{try{service.reservation(request("race","A",2));}catch(IllegalStateException expected){}});
   var deactivate=pool.submit(()->service.handleProductDeleted(new com.nithingodugu.ecommerce.common.event.ProductDeletedEvent("A")));
   reserve.get();deactivate.get();var inventory=service.getInventory("A");assertEquals(5,inventory.availableQuantity()+inventory.reservedQuantity());
  }finally{pool.shutdownNow();}
 }
}
