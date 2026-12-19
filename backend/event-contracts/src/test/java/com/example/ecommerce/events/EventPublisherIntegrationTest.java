package com.example.ecommerce.events;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaKraftBroker;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import tools.jackson.databind.json.JsonMapper;

class EventPublisherIntegrationTest {
    @Test
    void publishesKeyedEnvelopeToKafka() throws Exception {
        EmbeddedKafkaKraftBroker broker = new EmbeddedKafkaKraftBroker(1, 1, EventTopics.ORDER_EVENTS);
        broker.afterPropertiesSet();
        var producerProperties = KafkaTestUtils.producerProps(broker);
        var producerFactory = new DefaultKafkaProducerFactory<String, String>(producerProperties,
                new StringSerializer(), new StringSerializer());
        KafkaTemplate<String, String> template = new KafkaTemplate<>(producerFactory);
        var consumerProperties = KafkaTestUtils.consumerProps("event-contracts-test", "true", broker);
        consumerProperties.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        Consumer<String, String> consumer = new DefaultKafkaConsumerFactory<String, String>(consumerProperties,
                new StringDeserializer(), new StringDeserializer()).createConsumer();
        try {
            broker.consumeFromAnEmbeddedTopic(consumer, EventTopics.ORDER_EVENTS);
            EventPublisher publisher = new EventPublisher(template, JsonMapper.builder().build());
            publisher.publish(EventTopics.ORDER_EVENTS, 91L,
                    new SagaEvents.OrderCancelled(91L, 55L));
            ConsumerRecord<String, String> record = KafkaTestUtils.getSingleRecord(consumer,
                    EventTopics.ORDER_EVENTS, Duration.ofSeconds(10));
            EventEnvelope envelope = JsonMapper.builder().build().readValue(record.value(), EventEnvelope.class);
            assertThat(record.key()).isEqualTo("91");
            assertThat(envelope.eventType()).isEqualTo("OrderCancelled");
            assertThat(envelope.aggregateId()).isEqualTo("91");
            assertThat(envelope.payload()).contains("\"paymentId\":55");
        } finally {
            consumer.close();
            template.destroy();
            broker.destroy();
        }
    }
}
