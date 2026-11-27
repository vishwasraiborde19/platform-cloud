# platform-messaging (SDK)

One event envelope, a publisher and consumer support for Kafka. Connection settings stay in Spring Boot's
`spring.kafka.*`; this module adds the platform conventions on top.

```xml
<dependency>
  <groupId>com.platform</groupId>
  <artifactId>platform-messaging</artifactId>
</dependency>
```

## Envelope

```json
{ "header": { "source": "orders-service", "eventId": "…", "eventVersion": "1", "additionalProperties": {} },
  "eventName": "OrderPlaced", "eventType": "DOMAIN", "eventTime": "2026-11-27T10:15:30Z",
  "payload": { "orderId": "o-1" } }
```

`Event.of(source, name, type, payload)` fills the id, version and time.

## Produce

```java
@Autowired EventPublisher events;

events.publish("orders", orderId, Event.of("orders-service", "OrderPlaced", "DOMAIN", payload));   // async
events.publishAndWait("orders", orderId, event, Duration.ofSeconds(5));                            // blocking
```

The JSON envelope is the record value; `event-id`, `event-name` and `event-type` are also Kafka headers.

## Consume

```java
@Autowired EventReader reader;

@KafkaListener(topics = "orders", groupId = "billing")
void on(String message) {
    Event<OrderPlaced> event = reader.read(message, OrderPlaced.class);
    ...
}
```

A message that throws is retried, then parked on `<topic>.DLT`. A message that is not a valid envelope
(`EventFormatException`) skips the retries and goes straight to the dead-letter topic.

```yaml
platform:
  messaging:
    consumer:
      max-attempts: 3         # total tries per message
      backoff: 1s
      dead-letter-enabled: true
      dead-letter-suffix: .DLT
```

Provide your own `EventPublisher`, `EventReader` or `CommonErrorHandler` bean to replace any of these.
