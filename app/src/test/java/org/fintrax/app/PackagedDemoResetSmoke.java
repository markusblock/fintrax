package org.fintrax.app;

import org.fintrax.service.DemoProfileService;
import org.fintrax.service.PersistenceService;
import org.fintrax.service.ResetService;
import org.fintrax.store.DataRoot;
import org.fintrax.store.FintraxProperties;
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
        String[] previousOverrides = clearProfilePathOverrides();
        try {
            try (ConfigurableApplicationContext context = FintraxSpringBootstrap.start("--demo")) {
                requireDemoMode(context, "initial demo launch");
                requireSeeded(context.getBean(PersistenceService.class).root(), "initial demo launch");
                context.getBean(ResetService.class).reset(SEED_GROUPS);
                if (!context.getBean(PersistenceService.class).root().getDemoProfileState().isReseedPending()) {
                    throw new IllegalStateException("Demo reset did not schedule sample-data restoration");
                }
            }
            try (ConfigurableApplicationContext context = FintraxSpringBootstrap.start("--demo")) {
                requireDemoMode(context, "demo reset and reseed");
                requireSeeded(context.getBean(PersistenceService.class).root(), "demo reset and reseed");
            }
        } finally {
            restoreProfilePathOverrides(previousOverrides);
        }
        System.out.println("Packaged demo launch/reset/reseed smoke check passed");
    }

    private static String[] clearProfilePathOverrides() {
        String[] options = {"fintrax.config.path", "fintrax.storage.path", "fintrax.backup.path"};
        String[] previousValues = new String[options.length];
        for (int index = 0; index < options.length; index++) {
            previousValues[index] = System.getProperty(options[index]);
            System.clearProperty(options[index]);
        }
        return previousValues;
    }

    private static void restoreProfilePathOverrides(String[] previousValues) {
        String[] options = {"fintrax.config.path", "fintrax.storage.path", "fintrax.backup.path"};
        for (int index = 0; index < options.length; index++) {
            if (previousValues[index] == null) {
                System.clearProperty(options[index]);
            } else {
                System.setProperty(options[index], previousValues[index]);
            }
        }
    }

    private static void requireDemoMode(ConfigurableApplicationContext context, String operation) {
        boolean propertiesDemoMode = context.getBean(FintraxProperties.class).isDemoMode();
        boolean serviceDemoMode = context.getBean(DemoProfileService.class).isDemoMode();
        if (!propertiesDemoMode || !serviceDemoMode) {
            throw new IllegalStateException("Demo mode was not enabled after " + operation
                    + " (properties=" + propertiesDemoMode + ", service=" + serviceDemoMode + ")");
        }
    }

    private static void requireSeeded(DataRoot root, String operation) {
        if (root.getAccounts().isEmpty() || root.getTransactions().isEmpty()
                || root.getDemoProfileState().isReseedPending()) {
            throw new IllegalStateException("Demo profile was not seeded after " + operation
                    + " (accounts=" + root.getAccounts().size()
                    + ", transactions=" + root.getTransactions().size()
                    + ", initialized=" + root.getDemoProfileState().isInitialized()
                    + ", reseedPending=" + root.getDemoProfileState().isReseedPending() + ")");
        }
    }
}
