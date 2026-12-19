package com.example.ecommerce.events;

import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.KafkaAdmin.NewTopics;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaEventConfiguration {
    @Bean
    NewTopics sagaTopics() {
        return new NewTopics(
                topic(EventTopics.ORDER_EVENTS), topic(EventTopics.INVENTORY_EVENTS), topic(EventTopics.PAYMENT_EVENTS),
                topic(EventTopics.PRODUCT_EVENTS),
                topic(EventTopics.ORDER_EVENTS + ".DLT"), topic(EventTopics.INVENTORY_EVENTS + ".DLT"),
                topic(EventTopics.PAYMENT_EVENTS + ".DLT"), topic(EventTopics.PRODUCT_EVENTS + ".DLT"));
    }

    @Bean
    CommonErrorHandler kafkaEventErrorHandler(KafkaTemplate<?, ?> kafkaTemplate) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate,
                (record, exception) -> new TopicPartition(record.topic() + ".DLT", record.partition()));
        return new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 3L));
    }

    private org.apache.kafka.clients.admin.NewTopic topic(String name) {
        return TopicBuilder.name(name).partitions(3).replicas(1).build();
    }
}
