package org.fintrax.service;

import lombok.extern.slf4j.Slf4j;
import org.fintrax.model.*;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Slf4j
@Service
public class ActivityLogger {
    private static final int MAX_LOGS = 10_000;
    private final PersistenceService persistence;
    private long nextId = 1;

    public ActivityLogger(PersistenceService persistence) {
        this.persistence = persistence;
        initializeNextId();
    }

    private void initializeNextId() {
        nextId = persistence.root().getActivityLogs().stream()
                .mapToLong(ActivityLog::getId)
                .max()
                .orElse(0) + 1;
    }

    public void log(ActivityAction action, EntityType entityType, Long entityId, String description) {
        ActivityLog activityLog = ActivityLog.builder()
                .id(nextId++)
                .timestamp(LocalDateTime.now())
                .action(action)
                .entityType(entityType)
                .entityId(entityId)
                .description(description)
                .build();

        persistence.root().getActivityLogs().add(activityLog);

        if (persistence.root().getActivityLogs().size() > MAX_LOGS) {
            persistence.root().getActivityLogs().remove(0);
        }

        persistence.save(persistence.root().getActivityLogs());

        log.debug("Activity: {} {} {} - {}", action, entityType, entityId, description);
    }
}
