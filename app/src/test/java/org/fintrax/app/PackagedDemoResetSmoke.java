package org.fintrax.app;

import org.fintrax.service.PersistenceService;
import org.fintrax.service.ResetService;
import org.fintrax.store.DataRoot;
import org.fintrax.store.ResetGroup;
import org.springframework.context.ConfigurableApplicationContext;

import java.util.Set;

/** Runs a packaged demo reset/reseed cycle without launching the UI. */
public final class PackagedDemoResetSmoke {
    private static final Set<ResetGroup> SEED_GROUPS = Set.of(
            ResetGroup.ACCOUNTS_TRANSACTIONS_HISTORY,
            ResetGroup.CATEGORIES_RULES_LABELS);

    private PackagedDemoResetSmoke() {
    }

    public static void main(String[] args) {
        if (args.length != 0) {
            throw new IllegalArgumentException("No arguments expected");
        }
        try (ConfigurableApplicationContext context = FintraxSpringBootstrap.start("--demo")) {
            requireSeeded(context.getBean(PersistenceService.class).root(), "initial demo launch");
            context.getBean(ResetService.class).reset(SEED_GROUPS);
            if (!context.getBean(PersistenceService.class).root().getDemoProfileState().isReseedPending()) {
                throw new IllegalStateException("Demo reset did not schedule sample-data restoration");
            }
        }
        try (ConfigurableApplicationContext context = FintraxSpringBootstrap.start("--demo")) {
            requireSeeded(context.getBean(PersistenceService.class).root(), "demo reset and reseed");
        }
        System.out.println("Packaged demo launch/reset/reseed smoke check passed");
    }

    private static void requireSeeded(DataRoot root, String operation) {
        if (root.getAccounts().isEmpty() || root.getTransactions().isEmpty()
                || root.getDemoProfileState().isReseedPending()) {
            throw new IllegalStateException("Demo profile was not seeded after " + operation);
        }
    }
}
