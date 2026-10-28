package com.nithingodugu.ecommerce.inventoryservice;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
@org.springframework.kafka.test.context.EmbeddedKafka(partitions=1,topics={"delivery-test"})
class KafkaDeliveryIT {
 @Test void preservesEventIdentityThroughTheBroker(org.springframework.kafka.test.EmbeddedKafkaBroker broker) throws Exception {
  var producerProperties=org.springframework.kafka.test.utils.KafkaTestUtils.producerProps(broker);
  try(var producer=new org.apache.kafka.clients.producer.KafkaProducer<String,String>(producerProperties,new org.apache.kafka.common.serialization.StringSerializer(),new org.apache.kafka.common.serialization.StringSerializer());
      var consumer=new org.apache.kafka.clients.consumer.KafkaConsumer<String,String>(org.springframework.kafka.test.utils.KafkaTestUtils.consumerProps("delivery-test-group","false",broker),new org.apache.kafka.common.serialization.StringDeserializer(),new org.apache.kafka.common.serialization.StringDeserializer())){
   broker.consumeFromAnEmbeddedTopic(consumer,"delivery-test");
   var record=new org.apache.kafka.clients.producer.ProducerRecord<String,String>("delivery-test","order-1","payload");record.headers().add("eventId","stable-event".getBytes(java.nio.charset.StandardCharsets.UTF_8));producer.send(record).get(10,java.util.concurrent.TimeUnit.SECONDS);
   var received=org.springframework.kafka.test.utils.KafkaTestUtils.getSingleRecord(consumer,"delivery-test");assertEquals("order-1",received.key());assertEquals("stable-event",new String(received.headers().lastHeader("eventId").value(),java.nio.charset.StandardCharsets.UTF_8));
  }
 }
}
