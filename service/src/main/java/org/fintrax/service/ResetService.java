package org.fintrax.service;

import org.fintrax.fintx.PinStorage;
import org.fintrax.store.ResetGroup;
import org.springframework.stereotype.Service;

import java.util.Set;

@Service
public class ResetService {
    private final PersistenceService persistence;
    private final PinStorage pinStorage;

    public ResetService(PersistenceService persistence, PinStorage pinStorage) {
        this.persistence = persistence;
        this.pinStorage = pinStorage;
    }

    public void reset(Set<ResetGroup> groups) {
        persistence.reset(groups);
        if (groups.contains(ResetGroup.STORED_CREDENTIALS)) {
            pinStorage.clearAll();
        }
    }
}
