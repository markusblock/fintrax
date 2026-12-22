package org.fintrax.testkit;

import org.fintrax.store.DataRoot;
import org.fintrax.store.StoreManager;

import java.util.List;
import java.util.Objects;

/** Loads a {@link TestData} dataset into a data root or a running store. */
public final class TestDataStorage {
    private final TestData testData;

    public TestDataStorage(TestData testData) {
        this.testData = Objects.requireNonNull(testData, "testData");
    }

    /** Replaces root contents with these entity references; useful with in-memory persistence. */
    public void store(DataRoot root) {
        Objects.requireNonNull(root, "root");

        replace(root.getBanks(), List.of(testData.bankA));
        replace(root.getAccounts(), List.of(testData.accountA));
        replace(root.getTransactions(), List.of(
                testData.transactionA, testData.transactionB, testData.transactionC));
        replace(root.getCategories(), List.of(testData.categoryA, testData.categoryB, testData.categoryC));
        replace(root.getLabels(), List.of(testData.labelA, testData.labelB, testData.labelC));
        replace(root.getRules(), List.of(testData.ruleA, testData.ruleB, testData.ruleC));
        replace(root.getSyncLogs(), List.of(testData.syncLogA));
        replace(root.getActivityLogs(), List.of(testData.activityLogA));

        root.getSettings().clear();
        root.getSettings().put(testData.appSettingA.getKey(), testData.appSettingA);
    }

    /** Loads this dataset into a running store and persists the updated root. */
    public void store(StoreManager storeManager) {
        Objects.requireNonNull(storeManager, "storeManager");
        DataRoot root = storeManager.getRoot();
        store(root);
        storeManager.store(root);
        storeManager.store(root.getBanks());
        storeManager.store(root.getAccounts());
        storeManager.store(root.getTransactions());
        storeManager.store(root.getCategories());
        storeManager.store(root.getLabels());
        storeManager.store(root.getRules());
        storeManager.store(root.getSyncLogs());
        storeManager.store(root.getActivityLogs());
        storeManager.store(root.getSettings());
    }

    private static <T> void replace(List<T> target, List<T> source) {
        target.clear();
        target.addAll(source);
    }
}
