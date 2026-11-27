package com.platform.messaging;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** {@code platform.messaging.consumer.*}: how failed messages are retried and parked. */
@ConfigurationProperties("platform.messaging.consumer")
public class MessagingProperties {

    /** Total delivery attempts per message (first try included) before it is given up on. */
    private int maxAttempts = 3;
    /** Wait between attempts. */
    private Duration backoff = Duration.ofSeconds(1);
    /** Publish messages that still fail to {@code <topic><suffix>} instead of dropping them. */
    private boolean deadLetterEnabled = true;
    private String deadLetterSuffix = ".DLT";

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public void setMaxAttempts(int maxAttempts) {
        this.maxAttempts = maxAttempts;
    }

    public Duration getBackoff() {
        return backoff;
    }

    public void setBackoff(Duration backoff) {
        this.backoff = backoff;
    }

    public boolean isDeadLetterEnabled() {
        return deadLetterEnabled;
    }

    public void setDeadLetterEnabled(boolean deadLetterEnabled) {
        this.deadLetterEnabled = deadLetterEnabled;
    }

    public String getDeadLetterSuffix() {
        return deadLetterSuffix;
    }

    public void setDeadLetterSuffix(String deadLetterSuffix) {
        this.deadLetterSuffix = deadLetterSuffix;
    }
}
