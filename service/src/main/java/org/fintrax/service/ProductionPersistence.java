package org.fintrax.service;

import org.fintrax.store.ResetGroup;
import org.fintrax.store.StoreManager;

import java.util.Collection;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/** Adapts a {@link StoreManager} to the {@link PersistenceService} interface. */
public final class ProductionPersistence implements PersistenceService {
    private final StoreManager storeManager;
    private final AtomicBoolean shutdown = new AtomicBoolean(false);

    /**
     * Wraps an already-started StoreManager. Caller retains ownership of the StoreManager
     * lifecycle — this adapter's {@code shutdown()} delegates to it, and callers must not
     * call {@code StoreManager.shutdown()} separately.
     */
    public ProductionPersistence(StoreManager storeManager) {
        this.storeManager = storeManager;
    }

    @Override
    public org.fintrax.store.DataRoot root() {
        return storeManager.getRoot();
    }

    @Override
    public void save(Object entity) {
        if (!shutdown.get()) {
            storeManager.store(entity);
        }
    }

    @Override
    public void saveAll(Collection<?> entities) {
        if (!shutdown.get()) {
            storeManager.store(entities);
        }
    }

    @Override
    public boolean readyToRead() {
        return !shutdown.get() && storeManager.isAcceptingTasks();
    }

    @Override
    public void shutdown() {
        if (shutdown.compareAndSet(false, true)) {
            try {
                storeManager.shutdown();
            } catch (RuntimeException e) {
                throw new RuntimeException("Failed to shut down persistence", e);
            }
        }
    }

    @Override
    public org.fintrax.model.BankAccount findAccount(Long id) {
        return storeManager.getAccount(id);
    }

    @Override
    public org.fintrax.model.Transaction findTransaction(Long id) {
        return storeManager.getTransaction(id);
    }

    @Override
    public org.fintrax.model.Category findCategory(Long id) {
        return storeManager.getCategory(id);
    }

    @Override
    public org.fintrax.model.Label findLabel(Long id) {
        return storeManager.getLabel(id);
    }

    @Override
    public org.fintrax.model.Rule findRule(Long id) {
        return storeManager.getRule(id);
    }

    @Override
    public void createFullBackup(java.nio.file.Path backupPath) {
        if (!shutdown.get()) {
            storeManager.createFullBackup(backupPath);
        }
    }

    @Override
    public void reset(Set<ResetGroup> groups) {
        if (!shutdown.get()) {
            storeManager.reset(groups);
        }
    }
}
