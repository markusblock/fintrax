package org.fintrax.service;

import org.fintrax.fintx.PinStorage;
import org.fintrax.store.ResetGroup;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Set;

@Service
public class ResetService {
    private final PersistenceService persistence;
    private final PinStorage pinStorage;
    private final DemoProfileService demoProfileService;

    @Autowired
    public ResetService(PersistenceService persistence, PinStorage pinStorage,
                        DemoProfileService demoProfileService) {
        this.persistence = persistence;
        this.pinStorage = pinStorage;
        this.demoProfileService = demoProfileService;
    }

    public ResetService(PersistenceService persistence, PinStorage pinStorage) {
        this(persistence, pinStorage, null);
    }

    public void reset(Set<ResetGroup> groups) {
        persistence.reset(groups);
        if (groups.contains(ResetGroup.STORED_CREDENTIALS)) {
            pinStorage.clearAll();
        }
        if (demoProfileService != null && demoProfileService.isDemoMode()
                && groups.contains(ResetGroup.ACCOUNTS_TRANSACTIONS_HISTORY)
                && groups.contains(ResetGroup.CATEGORIES_RULES_LABELS)) {
            demoProfileService.scheduleReseed();
        }
    }
}
