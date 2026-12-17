package com.eurobake.common.audit;

import com.eurobake.common.security.CurrentUser;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Clock;

/**
 * Observer-style audit trail: domain services publish an {@link AuditEvent} and the listener writes
 * it in the same transaction just before commit, so a rolled-back change leaves no audit line.
 */
@Component
public class AuditTrail {

    public record AuditEvent(String actor, String activity) {
    }

    private final ApplicationEventPublisher events;
    private final ActivityLogRepository logs;
    private final Clock clock;

    public AuditTrail(ApplicationEventPublisher events, ActivityLogRepository logs, Clock clock) {
        this.events = events;
        this.logs = logs;
        this.clock = clock;
    }

    public void record(String activity) {
        record(CurrentUser.current().username(), activity);
    }

    public void record(String actor, String activity) {
        events.publishEvent(new AuditEvent(actor, activity));
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT, fallbackExecution = true)
    void write(AuditEvent event) {
        logs.save(new ActivityLog(event.actor(), event.activity(), clock.instant()));
    }
}
