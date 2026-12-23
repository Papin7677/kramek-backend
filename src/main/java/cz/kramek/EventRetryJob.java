package cz.kramek;

import java.time.Duration;

import org.springframework.modulith.events.IncompleteEventPublications;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Retries listeners that failed (mail server down, Packeta or GoPay unreachable) until they succeed. */
@Component
class EventRetryJob {
    private final IncompleteEventPublications events;

    EventRetryJob(IncompleteEventPublications events) { this.events = events; }

    @Scheduled(fixedDelayString = "PT5M", initialDelayString = "PT5M")
    void retry() {
        events.resubmitIncompletePublicationsOlderThan(Duration.ofMinutes(5));
    }
}
