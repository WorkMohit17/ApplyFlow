package com.applyflow.job_service.config;

import com.applyflow.job_service.dtos.events.envelopes.JobComparisonCompletedEnvelope;
import com.applyflow.job_service.dtos.events.envelopes.JobComparisonFailedEnvelope;
import com.applyflow.job_service.dtos.events.envelopes.JobComparisonRequestedEnvelope;
import com.applyflow.job_service.dtos.events.envelopes.JobExtractionCompletedEnvelope;
import com.applyflow.job_service.dtos.events.envelopes.JobExtractionFailedEnvelope;
import com.applyflow.job_service.dtos.events.envelopes.JobExtractionStartedEnvelope;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import org.springframework.kafka.support.serializer.JacksonJsonDeserializer;
import org.springframework.util.backoff.FixedBackOff;

import java.util.HashMap;
import java.util.Map;

@EnableKafka
@Configuration
public class KafkaConsumerConfig {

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
        jsonDeserializer.addTrustedPackages(
                "com.applyflow.job_service.dtos.events",
                "com.applyflow.job_service.dtos.events.dependents",
                "com.applyflow.job_service.dtos.events.envelopes"
        );

        ErrorHandlingDeserializer<T> valueDeserializer = new ErrorHandlingDeserializer<>(jsonDeserializer);
        ErrorHandlingDeserializer<String> keyDeserializer = new ErrorHandlingDeserializer<>(new StringDeserializer());

        return new DefaultKafkaConsumerFactory<>(baseConsumerConfigs(), keyDeserializer, valueDeserializer);
    }

    @Bean
    public DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, Object> kafkaTemplate) {
        DeadLetterPublishingRecoverer deadLetterRecoverer = new DeadLetterPublishingRecoverer(
                kafkaTemplate,
                (record, ex) -> new TopicPartition(record.topic() + ".DLT", record.partition())
        );

        DefaultErrorHandler errorHandler = new DefaultErrorHandler(deadLetterRecoverer, new FixedBackOff(2000L, 2L));
        errorHandler.addNotRetryableExceptions(
                IllegalArgumentException.class,
                DeserializationException.class
        );
        return errorHandler;
    }

    private <T> ConcurrentKafkaListenerContainerFactory<String, T> buildListenerFactory(
            ConsumerFactory<String, T> consumerFactory,
            DefaultErrorHandler kafkaErrorHandler
    ) {
        ConcurrentKafkaListenerContainerFactory<String, T> factory = new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory);
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.MANUAL_IMMEDIATE);
        factory.setCommonErrorHandler(kafkaErrorHandler);
        return factory;
    }

    @Bean
    public ConsumerFactory<String, JobExtractionStartedEnvelope> jobExtractionStartedConsumerFactory() {
        return buildJsonConsumerFactory(JobExtractionStartedEnvelope.class);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, JobExtractionStartedEnvelope> jobExtractionStartedKafkaListenerContainerFactory(
            DefaultErrorHandler kafkaErrorHandler
    ) {
        return buildListenerFactory(jobExtractionStartedConsumerFactory(), kafkaErrorHandler);
    }

    @Bean
    public ConsumerFactory<String, JobExtractionCompletedEnvelope> jobExtractionCompletedConsumerFactory() {
        return buildJsonConsumerFactory(JobExtractionCompletedEnvelope.class);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, JobExtractionCompletedEnvelope> jobExtractionCompletedKafkaListenerContainerFactory(
            DefaultErrorHandler kafkaErrorHandler
    ) {
        return buildListenerFactory(jobExtractionCompletedConsumerFactory(), kafkaErrorHandler);
    }

    @Bean
    public ConsumerFactory<String, JobExtractionFailedEnvelope> jobExtractionFailedConsumerFactory() {
        return buildJsonConsumerFactory(JobExtractionFailedEnvelope.class);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, JobExtractionFailedEnvelope> jobExtractionFailedKafkaListenerContainerFactory(
            DefaultErrorHandler kafkaErrorHandler
    ) {
        return buildListenerFactory(jobExtractionFailedConsumerFactory(), kafkaErrorHandler);
    }

    @Bean
    public ConsumerFactory<String, JobComparisonRequestedEnvelope> jobComparisonRequestedConsumerFactory() {
        return buildJsonConsumerFactory(JobComparisonRequestedEnvelope.class);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, JobComparisonRequestedEnvelope> jobComparisonRequestedKafkaListenerContainerFactory(
            DefaultErrorHandler kafkaErrorHandler
    ) {
        return buildListenerFactory(jobComparisonRequestedConsumerFactory(), kafkaErrorHandler);
    }

    @Bean
    public ConsumerFactory<String, JobComparisonCompletedEnvelope> jobComparisonCompletedConsumerFactory() {
        return buildJsonConsumerFactory(JobComparisonCompletedEnvelope.class);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, JobComparisonCompletedEnvelope> jobComparisonCompletedKafkaListenerContainerFactory(
            DefaultErrorHandler kafkaErrorHandler
    ) {
        return buildListenerFactory(jobComparisonCompletedConsumerFactory(), kafkaErrorHandler);
    }

    @Bean
    public ConsumerFactory<String, JobComparisonFailedEnvelope> jobComparisonFailedConsumerFactory() {
        return buildJsonConsumerFactory(JobComparisonFailedEnvelope.class);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, JobComparisonFailedEnvelope> jobComparisonFailedKafkaListenerContainerFactory(
            DefaultErrorHandler kafkaErrorHandler
    ) {
        return buildListenerFactory(jobComparisonFailedConsumerFactory(), kafkaErrorHandler);
    }
}