package com.platform.messaging;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.platform.messaging.consumer.EventFormatException;
import com.platform.messaging.consumer.EventReader;
import com.platform.messaging.producer.EventPublishException;
import com.platform.messaging.producer.KafkaEventPublisher;
import com.platform.messaging.producer.PublishResult;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.SendResult;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MessagingSdkTest {

    record OrderPlaced(String orderId, int items) {
    }

    private final ObjectMapper mapper = JsonMapper.builderWithJackson2Defaults().build();
    private final EventReader reader = new EventReader(mapper);

    @SuppressWarnings("unchecked")
    private KafkaTemplate<String, String> templateReturning(String topic, int partition, long offset) {
        KafkaTemplate<String, String> template = mock(KafkaTemplate.class);
        RecordMetadata metadata = new RecordMetadata(new TopicPartition(topic, partition), offset, 0, 0L, 0, 0);
        SendResult<String, String> result = new SendResult<>(null, metadata);
        when(template.send(any(ProducerRecord.class))).thenReturn(CompletableFuture.completedFuture(result));
        return template;
    }

    @Test
    @SuppressWarnings("unchecked")
    void publishedEventsAreJsonEnvelopesWithHeaders() throws Exception {
        KafkaTemplate<String, String> template = templateReturning("orders", 2, 41L);
        var publisher = new KafkaEventPublisher(template, mapper);
        Event<OrderPlaced> event = Event.of("orders-service", "OrderPlaced", "DOMAIN", new OrderPlaced("o-1", 3));

        PublishResult result = publisher.publishAndWait("orders", "o-1", event, Duration.ofSeconds(1));

        assertThat(result).isEqualTo(new PublishResult("orders", 2, 41L));
        ArgumentCaptor<ProducerRecord<String, String>> captor = ArgumentCaptor.forClass(ProducerRecord.class);
        org.mockito.Mockito.verify(template).send(captor.capture());
        ProducerRecord<String, String> sent = captor.getValue();
        assertThat(sent.key()).isEqualTo("o-1");
        JsonNode json = mapper.readTree(sent.value());
        assertThat(json.at("/header/source").asString("")).isEqualTo("orders-service");
        assertThat(json.at("/payload/orderId").asString("")).isEqualTo("o-1");
        assertThat(new String(sent.headers().lastHeader("event-name").value(), StandardCharsets.UTF_8))
                .isEqualTo("OrderPlaced");
        assertThat(sent.headers().lastHeader("event-id")).isNotNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void aBrokerFailureSurfacesAsEventPublishException() {
        KafkaTemplate<String, String> template = mock(KafkaTemplate.class);
        when(template.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker down")));
        var publisher = new KafkaEventPublisher(template, mapper);

        assertThatThrownBy(() -> publisher.publishAndWait("t", "k", Event.of("s", "n", "t", "x"), Duration.ofSeconds(1)))
                .isInstanceOf(EventPublishException.class)
                .hasRootCauseMessage("broker down");
    }

    @Test
    @SuppressWarnings("unchecked")
    void aTemplateThatThrowsStillReportsThroughTheFuture() {
        KafkaTemplate<String, String> template = mock(KafkaTemplate.class);
        when(template.send(any(ProducerRecord.class))).thenThrow(new IllegalStateException("no metadata"));
        var publisher = new KafkaEventPublisher(template, mapper);

        var future = publisher.publish("t", "k", Event.of("s", "n", "t", "x"));

        assertThat(future).isCompletedExceptionally();
        assertThatThrownBy(() -> publisher.publishAndWait("t", "k", Event.of("s", "n", "t", "x"), Duration.ofSeconds(1)))
                .isInstanceOf(EventPublishException.class)
                .hasMessageContaining("Could not send to t");
    }

    @Test
    void whatTheProducerWritesTheConsumerReads() throws Exception {
        Event<OrderPlaced> event = Event.of("orders-service", "OrderPlaced", "DOMAIN", new OrderPlaced("o-9", 1));

        Event<OrderPlaced> back = reader.read(mapper.writeValueAsString(event), OrderPlaced.class);

        assertThat(back.payload()).isEqualTo(new OrderPlaced("o-9", 1));
        assertThat(back.header().eventId()).isEqualTo(event.header().eventId());
        assertThat(back.eventName()).isEqualTo("OrderPlaced");
    }

    @Test
    void theEnvelopeCanBeReadWithoutKnowingThePayloadType() {
        Event<JsonNode> event = reader.read("{\"header\":{\"source\":\"x\"},\"eventName\":\"n\",\"payload\":{\"a\":1}}");

        assertThat(event.payload().get("a").asInt(0)).isEqualTo(1);
        assertThat(event.header().additionalProperties()).isEmpty();
    }

    @Test
    void malformedMessagesAreRejectedAsFormatErrors() {
        assertThatThrownBy(() -> reader.read("{not json", OrderPlaced.class)).isInstanceOf(EventFormatException.class);
        assertThatThrownBy(() -> reader.read("  ", OrderPlaced.class)).isInstanceOf(EventFormatException.class);
    }

    @Test
    void autoConfigurationAddsPublisherReaderAndErrorHandlerOnTopOfSpringKafka() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class, KafkaAutoConfiguration.class,
                        MessagingAutoConfiguration.class))
                .withPropertyValues("spring.kafka.bootstrap-servers=localhost:9092",
                        "platform.messaging.consumer.max-attempts=5")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(com.platform.messaging.producer.EventPublisher.class);
                    assertThat(ctx).hasSingleBean(EventReader.class);
                    assertThat(ctx.getBean(CommonErrorHandler.class)).isInstanceOf(DefaultErrorHandler.class);
                    assertThat(ctx.getBean(MessagingProperties.class).getMaxAttempts()).isEqualTo(5);
                });
    }

    @Test
    void withoutKafkaConfigurationOnlyTheReaderIsAvailableAndNothingBreaks() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class, MessagingAutoConfiguration.class))
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(EventReader.class);
                    assertThat(ctx).doesNotHaveBean(com.platform.messaging.producer.EventPublisher.class);
                });
    }

    @Test
    void headersAreNeverNull() {
        assertThat(new EventHeader("s", "id", "1", null).additionalProperties()).isEqualTo(Map.of());
    }
}
