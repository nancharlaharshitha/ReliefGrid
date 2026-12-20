package com.reliefgrid.aws;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.reliefgrid.model.Enums;
import com.reliefgrid.model.EventOutbox;
import com.reliefgrid.repository.EventOutboxRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.PublishRequest;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

import java.time.Instant;
import java.util.Map;

@Service
public class EventPublisherService {
    private static final Logger log = LoggerFactory.getLogger(EventPublisherService.class);

    private final AwsProperties props;
    private final SqsClient sqsClient;
    private final SnsClient snsClient;
    private final EventOutboxRepository outboxRepo;
    private final ObjectMapper objectMapper;

    public EventPublisherService(
        AwsProperties props,
        ObjectProvider<SqsClient> sqsProvider,
        ObjectProvider<SnsClient> snsProvider,
        EventOutboxRepository outboxRepo,
        ObjectMapper objectMapper
    ) {
        this.props = props;
        this.sqsClient = sqsProvider.getIfAvailable();
        this.snsClient = snsProvider.getIfAvailable();
        this.outboxRepo = outboxRepo;
        this.objectMapper = objectMapper;
    }

    public void publishQueueEvent(String eventType, String aggregateType, String aggregateId, Map<String, Object> payload) {
        String json = toJson(payload);
        EventOutbox entry = new EventOutbox();
        entry.setEventType(eventType);
        entry.setAggregateType(aggregateType);
        entry.setAggregateId(aggregateId);
        entry.setPayload(json);

        boolean sqsReady = props.isEnabled() && sqsClient != null
            && props.getSqs().getQueueUrl() != null && !props.getSqs().getQueueUrl().isBlank();
        entry.setChannel(sqsReady ? "SQS" : "LOCAL");

        if (sqsReady) {
            try {
                sqsClient.sendMessage(SendMessageRequest.builder()
                    .queueUrl(props.getSqs().getQueueUrl())
                    .messageBody(json)
                    .build());
                entry.setStatus(Enums.OutboxStatus.PUBLISHED);
                entry.setPublishedAt(Instant.now());
                log.info("Published SQS event type={} aggregate={}:{}", eventType, aggregateType, aggregateId);
            } catch (Exception ex) {
                entry.setStatus(Enums.OutboxStatus.FAILED);
                entry.setErrorMessage(ex.getMessage());
                log.warn("SQS publish failed for {} ({}): {}", eventType, aggregateId, ex.getMessage());
            }
        } else {
            entry.setStatus(Enums.OutboxStatus.PUBLISHED);
            entry.setPublishedAt(Instant.now());
            log.info("[LOCAL-EVENT] type={} aggregate={}:{} payload={}", eventType, aggregateType, aggregateId, json);
        }
        outboxRepo.save(entry);
    }

    public void publishAlert(String subject, String eventType, String aggregateType, String aggregateId, Map<String, Object> payload) {
        String json = toJson(payload);
        EventOutbox entry = new EventOutbox();
        entry.setEventType(eventType);
        entry.setAggregateType(aggregateType);
        entry.setAggregateId(aggregateId);
        entry.setPayload(json);

        boolean snsReady = props.isEnabled() && snsClient != null
            && props.getSns().getTopicArn() != null && !props.getSns().getTopicArn().isBlank();
        entry.setChannel(snsReady ? "SNS" : "LOCAL");

        if (snsReady) {
            try {
                snsClient.publish(PublishRequest.builder()
                    .topicArn(props.getSns().getTopicArn())
                    .subject(subject.length() > 100 ? subject.substring(0, 100) : subject)
                    .message(json)
                    .build());
                entry.setStatus(Enums.OutboxStatus.PUBLISHED);
                entry.setPublishedAt(Instant.now());
                log.info("Published SNS alert subject='{}' aggregate={}:{}", subject, aggregateType, aggregateId);
            } catch (Exception ex) {
                entry.setStatus(Enums.OutboxStatus.FAILED);
                entry.setErrorMessage(ex.getMessage());
                log.warn("SNS publish failed for '{}': {}", subject, ex.getMessage());
            }
        } else {
            entry.setStatus(Enums.OutboxStatus.PUBLISHED);
            entry.setPublishedAt(Instant.now());
            log.info("[LOCAL-ALERT] subject='{}' payload={}", subject, json);
        }
        outboxRepo.save(entry);
    }

    public boolean isSqsActive() {
        return props.isEnabled() && sqsClient != null
            && props.getSqs().getQueueUrl() != null && !props.getSqs().getQueueUrl().isBlank();
    }

    public boolean isSnsActive() {
        return props.isEnabled() && snsClient != null
            && props.getSns().getTopicArn() != null && !props.getSns().getTopicArn().isBlank();
    }

    private String toJson(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception ex) {
            return payload.toString();
        }
    }
}
