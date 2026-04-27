package com.banking.auth.kafka;

import com.banking.common.event.OtpMailEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class MailEventProducer {

    private static final String TOPIC = "mail.otp";

    private final KafkaTemplate<String, OtpMailEvent> kafkaTemplate;

    public void send(OtpMailEvent event) {
        kafkaTemplate.send(TOPIC, event.getUserId(), event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish OtpMailEvent for userId={} type={}",
                                event.getUserId(), event.getEmailType(), ex);
                    } else {
                        log.debug("Published OtpMailEvent userId={} type={} offset={}",
                                event.getUserId(), event.getEmailType(),
                                result.getRecordMetadata().offset());
                    }
                });
    }
}

