package com.applyflow.analytics_service.config;

import com.applyflow.analytics_service.dtos.events.envelopes.ApplicationSelectedEnvelope;
import com.applyflow.analytics_service.dtos.events.envelopes.ApplicationSubmittedEnvelope;
import com.applyflow.analytics_service.dtos.events.envelopes.JobComparisonCompletedEnvelope;
import com.applyflow.analytics_service.dtos.events.envelopes.JobExtractionCompletedEnvelope;
import com.applyflow.analytics_service.dtos.events.envelopes.JobExtractionRequestedEnvelope;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.Serializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.DelegatingByTypeSerializer;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import org.springframework.kafka.support.serializer.JacksonJsonDeserializer;
import org.springframework.kafka.support.serializer.JacksonJsonSerializer;
import org.springframework.util.backoff.FixedBackOff;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

@EnableKafka
@Configuration
public class KafkaConsumerConfig {

    private static final String[] TRUSTED_EVENT_PACKAGES = {
            "com.applyflow.analytics_service.dtos.events",
            "com.applyflow.analytics_service.dtos.events.dependents",
            "com.applyflow.analytics_service.dtos.events.envelopes"
    };

    @Value("${spring.kafka.bootstrap-servers}")
    private String bootstrapServers;

    @Value("${spring.kafka.consumer.group-id}")
    private String groupId;

    private Map<String, Object> baseConsumerConfigs() {
        Map<String, Object> props = new HashMap<>();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        props.put(ConsumerConfig.GROUP_ID_CONFIG, groupId);
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
        return props;
    }

    private <T> ConsumerFactory<String, T> buildJsonConsumerFactory(Class<T> targetType) {
        JacksonJsonDeserializer<T> jsonDeserializer = new JacksonJsonDeserializer<>(targetType, false);
        jsonDeserializer.addTrustedPackages(TRUSTED_EVENT_PACKAGES);

        ErrorHandlingDeserializer<T> valueDeserializer = new ErrorHandlingDeserializer<>(jsonDeserializer);
        ErrorHandlingDeserializer<String> keyDeserializer = new ErrorHandlingDeserializer<>(new StringDeserializer());

        return new DefaultKafkaConsumerFactory<>(baseConsumerConfigs(), keyDeserializer, valueDeserializer);
    }

    private <T> ConcurrentKafkaListenerContainerFactory<String, T> buildListenerFactory(
            ConsumerFactory<String, T> consumerFactory,
            DefaultErrorHandler kafkaErrorHandler
    ) {
        ConcurrentKafkaListenerContainerFactory<String, T> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory);
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.MANUAL_IMMEDIATE);
        factory.setCommonErrorHandler(kafkaErrorHandler);
        return factory;
    }

    @Bean(name = "dltProducerFactory")
    public ProducerFactory<String, Object> dltProducerFactory() {
        Map<String, Object> props = new HashMap<>();
        props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        props.put(ProducerConfig.ACKS_CONFIG, "all");
        props.put(ProducerConfig.RETRIES_CONFIG, 3);
        props.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);

        Map<Class<?>, Serializer<?>> delegates = new LinkedHashMap<>();
        delegates.put(byte[].class, new ByteArraySerializer());
        delegates.put(Object.class, new JacksonJsonSerializer<>().noTypeInfo());
        DelegatingByTypeSerializer valueSerializer = new DelegatingByTypeSerializer(delegates, true);

        return new DefaultKafkaProducerFactory<>(props, new StringSerializer(), valueSerializer);
    }

    @Bean(name = "dltKafkaTemplate")
    public KafkaTemplate<String, Object> dltKafkaTemplate(
            @Qualifier("dltProducerFactory") ProducerFactory<String, Object> dltProducerFactory
    ) {
        return new KafkaTemplate<>(dltProducerFactory);
    }

    @Bean
    public DefaultErrorHandler kafkaErrorHandler(
            @Qualifier("dltKafkaTemplate") KafkaTemplate<String, Object> dltKafkaTemplate
    ) {
        DeadLetterPublishingRecoverer deadLetterRecoverer = new DeadLetterPublishingRecoverer(
                dltKafkaTemplate,
                (record, ex) -> new TopicPartition(record.topic() + ".analytics.DLT", record.partition())
        );

        DefaultErrorHandler errorHandler =
                new DefaultErrorHandler(deadLetterRecoverer, new FixedBackOff(2000L, 2L));
        errorHandler.addNotRetryableExceptions(
                IllegalArgumentException.class,
                DeserializationException.class
        );
        return errorHandler;
    }

    @Bean
    public ConsumerFactory<String, JobExtractionRequestedEnvelope> jobExtractionRequestedConsumerFactory() {
        return buildJsonConsumerFactory(JobExtractionRequestedEnvelope.class);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, JobExtractionRequestedEnvelope>
    jobExtractionRequestedKafkaListenerContainerFactory(DefaultErrorHandler kafkaErrorHandler) {
        return buildListenerFactory(jobExtractionRequestedConsumerFactory(), kafkaErrorHandler);
    }

    @Bean
    public ConsumerFactory<String, JobExtractionCompletedEnvelope> jobExtractionCompletedConsumerFactory() {
        return buildJsonConsumerFactory(JobExtractionCompletedEnvelope.class);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, JobExtractionCompletedEnvelope>
    jobExtractionCompletedKafkaListenerContainerFactory(DefaultErrorHandler kafkaErrorHandler) {
        return buildListenerFactory(jobExtractionCompletedConsumerFactory(), kafkaErrorHandler);
    }

    @Bean
    public ConsumerFactory<String, JobComparisonCompletedEnvelope> jobComparisonCompletedConsumerFactory() {
        return buildJsonConsumerFactory(JobComparisonCompletedEnvelope.class);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, JobComparisonCompletedEnvelope>
    jobComparisonCompletedKafkaListenerContainerFactory(DefaultErrorHandler kafkaErrorHandler) {
        return buildListenerFactory(jobComparisonCompletedConsumerFactory(), kafkaErrorHandler);
    }

    @Bean
    public ConsumerFactory<String, ApplicationSelectedEnvelope> applicationSelectedConsumerFactory() {
        return buildJsonConsumerFactory(ApplicationSelectedEnvelope.class);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, ApplicationSelectedEnvelope>
    applicationSelectedKafkaListenerContainerFactory(DefaultErrorHandler kafkaErrorHandler) {
        return buildListenerFactory(applicationSelectedConsumerFactory(), kafkaErrorHandler);
    }

    @Bean
    public ConsumerFactory<String, ApplicationSubmittedEnvelope> applicationSubmittedConsumerFactory() {
        return buildJsonConsumerFactory(ApplicationSubmittedEnvelope.class);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, ApplicationSubmittedEnvelope>
    applicationSubmittedKafkaListenerContainerFactory(DefaultErrorHandler kafkaErrorHandler) {
        return buildListenerFactory(applicationSubmittedConsumerFactory(), kafkaErrorHandler);
    }
}