package org.fintrax.model;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

@Data
@NoArgsConstructor
public class DemoProfileState {
    private boolean initialized;
    private boolean reseedPending;
    private Map<Long, LocalDate> feedCursors = new HashMap<>();
    private Map<Long, LocalDate> pendingFeedBatchEnds = new HashMap<>();

    public Map<Long, LocalDate> getFeedCursors() {
        if (feedCursors == null) {
            feedCursors = new HashMap<>();
        }
        return feedCursors;
    }

    public Map<Long, LocalDate> getPendingFeedBatchEnds() {
        if (pendingFeedBatchEnds == null) {
            pendingFeedBatchEnds = new HashMap<>();
        }
        return pendingFeedBatchEnds;
    }
}
