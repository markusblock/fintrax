package org.fintrax.service;

import org.fintrax.model.BankAccount;
import org.fintrax.model.Category;
import org.fintrax.model.Label;
import org.fintrax.model.Rule;
import org.fintrax.model.Transaction;
import org.fintrax.store.DataRoot;
import org.fintrax.store.ResetGroup;

import java.nio.file.Path;
import java.util.Collection;
import java.util.Objects;
import java.util.Set;

public final class InMemoryPersistence implements PersistenceService {
    private final DataRoot root = new DataRoot();
    private boolean shutdown;

    public InMemoryPersistence() {}

    @Override
    public DataRoot root() {
        return root;
    }

    // Domain objects are mutated in place in the test aggregate; no storage engine is involved.
    @Override
    public void save(Object entity) {}

    @Override
    public void saveAll(Collection<?> entities) {}

    @Override
    public boolean readyToRead() {
        return !shutdown;
    }

    @Override
    public void shutdown() {
        shutdown = true;
    }

    @Override
    public BankAccount findAccount(Long id) {
        return root.getAccounts().stream().filter(account -> Objects.equals(account.getId(), id))
                .findFirst().orElse(null);
    }

    @Override
    public Transaction findTransaction(Long id) {
        return root.getTransactions().stream().filter(transaction -> Objects.equals(transaction.getId(), id))
                .findFirst().orElse(null);
    }

    @Override
    public Category findCategory(Long id) {
        return root.getCategories().stream().filter(category -> Objects.equals(category.getId(), id))
                .findFirst().orElse(null);
    }

    @Override
    public Label findLabel(Long id) {
        return root.getLabels().stream().filter(label -> Objects.equals(label.getId(), id))
                .findFirst().orElse(null);
    }

    @Override
    public Rule findRule(Long id) {
        return root.getRules().stream().filter(rule -> Objects.equals(rule.getId(), id))
                .findFirst().orElse(null);
    }

    @Override
    public void createFullBackup(Path backupPath) {
        throw new UnsupportedOperationException("Backup is not supported by in-memory persistence");
    }

    @Override
    public void reset(Set<ResetGroup> groups) {
        if (groups.contains(ResetGroup.ACCOUNTS_TRANSACTIONS_HISTORY)) {
            root.getBanks().clear();
            root.getAccounts().clear();
            root.getTransactions().clear();
            root.getSyncLogs().clear();
            root.getActivityLogs().clear();
        }
        if (groups.contains(ResetGroup.CATEGORIES_RULES_LABELS)) {
            root.getCategories().clear();
            root.getRules().clear();
            root.getLabels().clear();
            root.getTransactions().forEach(transaction -> {
                transaction.setCategoryId(null);
                transaction.setLabelIds(new java.util.HashSet<>());
            });
        }
        if (groups.contains(ResetGroup.APPLICATION_SETTINGS)) {
            root.getSettings().clear();
        }
    }
}
