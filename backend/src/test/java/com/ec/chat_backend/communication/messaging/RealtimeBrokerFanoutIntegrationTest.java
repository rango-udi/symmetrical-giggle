package com.ec.chat_backend.communication.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.rabbitmq.client.GetResponse;
import com.ec.chat_backend.communication.messaging.application.event.MessageRealtimeEvent;
import com.ec.chat_backend.communication.messaging.application.event.MessageRealtimePayload;
import com.ec.chat_backend.communication.messaging.infrastructure.websocket.ConversationWebSocketHandler;
import com.ec.chat_backend.communication.messaging.infrastructure.websocket.RealtimeBrokerEventListener;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import tools.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AnonymousQueue;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.FanoutExchange;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import com.ec.chat_backend.communication.messaging.infrastructure.websocket.RealtimeBrokerConfig;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * Verifies that the fan-out topology delivers each event to every Backend instance queue.
 */
@Testcontainers(disabledWithoutDocker = true)
class RealtimeBrokerFanoutIntegrationTest {

    /** Isolated RabbitMQ broker used by the integration test. */
    @Container
    private static final RabbitMQContainer RABBITMQ =
            new RabbitMQContainer(DockerImageName.parse("rabbitmq:3.13-management"))
                    .withAdminUser("test-user")
                    .withAdminPassword("test-password");

    /**
     * Broadcasts one event to two independently declared instance queues.
     */
    @Test
    void fanoutExchangeDeliversEveryEventToEveryInstanceQueue() {
        CachingConnectionFactory connectionFactory =
                new CachingConnectionFactory(RABBITMQ.getHost(), RABBITMQ.getAmqpPort());
        connectionFactory.setUsername("test-user");
        connectionFactory.setPassword("test-password");

        try {
            RabbitAdmin admin = new RabbitAdmin(connectionFactory);
            FanoutExchange exchange = new FanoutExchange(
                    "chat.realtime.events.integration-test",
                    false,
                    true);
            AnonymousQueue firstInstanceQueue = new AnonymousQueue();
            AnonymousQueue secondInstanceQueue = new AnonymousQueue();

            admin.declareExchange(exchange);
            admin.declareQueue(firstInstanceQueue);
            admin.declareQueue(secondInstanceQueue);
            admin.declareBinding(BindingBuilder.bind(firstInstanceQueue).to(exchange));
            admin.declareBinding(BindingBuilder.bind(secondInstanceQueue).to(exchange));

            RabbitTemplate template = new RabbitTemplate(connectionFactory);
            String eventPayload = "{\"eventId\":\"event-1\",\"eventType\":\"MESSAGE_CREATED\"}";
            template.convertAndSend(exchange.getName(), "", eventPayload);

            assertEquals(eventPayload, template.receiveAndConvert(firstInstanceQueue.getName(), 5_000));
            assertEquals(eventPayload, template.receiveAndConvert(secondInstanceQueue.getName(), 5_000));
        } finally {
            connectionFactory.destroy();
        }
    }
    /**
     * Dispatches one broker event through two independent instance listeners and handlers.
     */
    @Test
    void fanoutEventReachesIndependentInstanceListeners() {
        CachingConnectionFactory connectionFactory =
                new CachingConnectionFactory(RABBITMQ.getHost(), RABBITMQ.getAmqpPort());
        connectionFactory.setUsername("test-user");
        connectionFactory.setPassword("test-password");

        try {
            RabbitAdmin admin = new RabbitAdmin(connectionFactory);
            FanoutExchange exchange = new FanoutExchange(
                    "chat.realtime.events.instance-test." + UUID.randomUUID(),
                    false,
                    true);
            AnonymousQueue firstInstanceQueue = new AnonymousQueue();
            AnonymousQueue secondInstanceQueue = new AnonymousQueue();

            admin.declareExchange(exchange);
            admin.declareQueue(firstInstanceQueue);
            admin.declareQueue(secondInstanceQueue);
            admin.declareBinding(BindingBuilder.bind(firstInstanceQueue).to(exchange));
            admin.declareBinding(BindingBuilder.bind(secondInstanceQueue).to(exchange));

            MessageRealtimePayload payload = new MessageRealtimePayload(
                    "message-1",
                    "conversation-1",
                    "sender-1",
                    "Hello from the fan-out exchange",
                    "client-message-1",
                    "SENT",
                    Instant.parse("2026-12-09T04:00:00Z"),
                    null,
                    null,
                    null,
                    null,
                    null,
                    0,
                    List.of());
            MessageRealtimeEvent event = new MessageRealtimeEvent(
                    "event-1",
                    "MESSAGE_CREATED",
                    Instant.parse("2026-12-09T04:00:01Z"),
                    "conversation-1",
                    1,
                    payload);

            ObjectMapper firstMapper = mock(ObjectMapper.class);
            ObjectMapper secondMapper = mock(ObjectMapper.class);
            when(firstMapper.readValue(any(String.class), eq(MessageRealtimeEvent.class)))
                    .thenReturn(event);
            when(secondMapper.readValue(any(String.class), eq(MessageRealtimeEvent.class)))
                    .thenReturn(event);
            ConversationWebSocketHandler firstHandler = mock(ConversationWebSocketHandler.class);
            ConversationWebSocketHandler secondHandler = mock(ConversationWebSocketHandler.class);
            RealtimeBrokerEventListener firstListener =
                    new RealtimeBrokerEventListener(firstMapper, firstHandler);
            RealtimeBrokerEventListener secondListener =
                    new RealtimeBrokerEventListener(secondMapper, secondHandler);

            RabbitTemplate template = new RabbitTemplate(connectionFactory);
            String serializedEvent = "{\\"eventId\\":\\"event-1\\"}";
            template.convertAndSend(exchange.getName(), "", serializedEvent);

            Object firstDelivery = template.receiveAndConvert(firstInstanceQueue.getName(), 5_000);
            Object secondDelivery = template.receiveAndConvert(secondInstanceQueue.getName(), 5_000);
            assertNotNull(firstDelivery);
            assertNotNull(secondDelivery);

            firstListener.onRealtimeEvent(firstDelivery.toString());
            secondListener.onRealtimeEvent(secondDelivery.toString());

            verify(firstHandler).onMessageEvent(event);
            verify(secondHandler).onMessageEvent(event);
            assertTrue(firstInstanceQueue.getName().startsWith("amq."));
            assertTrue(secondInstanceQueue.getName().startsWith("amq."));
        } finally {
            connectionFactory.destroy();
        }
    }

    /**
     * Routes a rejected instance delivery to the durable dead-letter queue.
     */
    @Test
    void rejectedInstanceDeliveryIsRetainedInDeadLetterQueue() {
        CachingConnectionFactory connectionFactory =
                new CachingConnectionFactory(RABBITMQ.getHost(), RABBITMQ.getAmqpPort());
        connectionFactory.setUsername("test-user");
        connectionFactory.setPassword("test-password");

        try {
            RealtimeBrokerConfig config = new RealtimeBrokerConfig();
            RabbitAdmin admin = new RabbitAdmin(connectionFactory);
            FanoutExchange exchange = config.realtimeEventsExchange();
            DirectExchange deadLetterExchange = config.realtimeEventsDeadLetterExchange();
            Queue instanceQueue = config.realtimeEventsQueue();
            Queue deadLetterQueue = config.realtimeEventsDeadLetterQueue();

            admin.declareExchange(exchange);
            admin.declareExchange(deadLetterExchange);
            String instanceQueueName = admin.declareQueue(instanceQueue);
            admin.declareQueue(deadLetterQueue);
            admin.declareBinding(config.realtimeEventsBinding(instanceQueue, exchange));
            admin.declareBinding(
                    config.realtimeEventsDeadLetterBinding(deadLetterQueue, deadLetterExchange));

            RabbitTemplate template = new RabbitTemplate(connectionFactory);
            String eventPayload = "{\"eventId\":\"event-failed\",\"eventType\":\"MESSAGE_CREATED\"}";
            template.convertAndSend(exchange.getName(), "", eventPayload);

            template.execute(channel -> {
                GetResponse delivery = channel.basicGet(instanceQueueName, false);
                assertNotNull(delivery);
                channel.basicReject(delivery.getEnvelope().getDeliveryTag(), false);
                return null;
            });

            assertEquals(eventPayload, template.receiveAndConvert(deadLetterQueue.getName(), 5_000));
        } finally {
            connectionFactory.destroy();
        }
    }

}
