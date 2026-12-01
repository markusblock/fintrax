package org.fintrax.service;

import org.fintrax.model.SyncLog;

import java.time.LocalDate;
import java.util.List;

public record SyncResult(SyncLog syncLog, List<Long> newTransactionIds, boolean authenticationFailed,
                         LocalDate minFetchedBookingDate, LocalDate maxFetchedBookingDate) {
    public SyncResult(SyncLog syncLog, List<Long> newTransactionIds) {
        this(syncLog, newTransactionIds, false, null, null);
    }

    public SyncResult(SyncLog syncLog, List<Long> newTransactionIds, boolean authenticationFailed) {
        this(syncLog, newTransactionIds, authenticationFailed, null, null);
    }

    public SyncResult {
        newTransactionIds = List.copyOf(newTransactionIds);
    }
}
