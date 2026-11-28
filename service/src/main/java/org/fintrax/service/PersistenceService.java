package org.fintrax.service;

import java.util.Collection;
import java.util.Set;

/**
 * Abstraction over the persistent data layer. Used by all service classes,
 * allowing test doubles to skip Eclipse Store initialization entirely.
 */
public interface PersistenceService {

    /** Returns the application root aggregate. */
    org.fintrax.store.DataRoot root();

    /** Persist a single entity. */
    void save(Object entity);

    /** Persist a collection (e.g. all accounts after adding/removing). */
    void saveAll(Collection<?> entities);

    /** Check whether the store accepts operations (not shut down). */
    boolean readyToRead();

    /** Graceful shutdown — release any resources. */
    void shutdown();

    // ── Entity finders ──────────────────────────────────────────────────────────

    org.fintrax.model.BankAccount findAccount(Long id);
    org.fintrax.model.Transaction findTransaction(Long id);
    org.fintrax.model.Category findCategory(Long id);
    org.fintrax.model.Label findLabel(Long id);
    org.fintrax.model.Rule findRule(Long id);

    // ── Eclipse Store specific (used by BackupService and SyncService) ──────────

    /** Creates a point-in-time full backup at the given directory. */
    void createFullBackup(java.nio.file.Path backupPath);

    /** Resets one or more groups of entities in the root aggregate. */
    void reset(Set<org.fintrax.store.ResetGroup> groups);
}
