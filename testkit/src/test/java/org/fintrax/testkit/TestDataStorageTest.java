package org.fintrax.testkit;

import org.fintrax.model.*;
import org.fintrax.store.DataRoot;
import org.fintrax.store.StoreManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class TestDataStorageTest {

    @Test
    void simpleTestDataContainsThreeLinkedTransactionScenarios(TestInfo testInfo) {
        TestData testData = testData(testInfo);

        assertAll(
                () -> assertEquals(TestData.BANK_ID, testData.bankA.getId()),
                () -> assertEquals(TestData.ACCOUNT_ID, testData.accountA.getId()),
                () -> assertEquals(TestData.ACCOUNT_ID, testData.transactionA.getAccountId()),
                () -> assertEquals(TestData.ACCOUNT_ID, testData.transactionB.getAccountId()),
                () -> assertEquals(TestData.ACCOUNT_ID, testData.transactionC.getAccountId()),
                () -> assertEquals(TestData.CATEGORY_A_ID, testData.transactionA.getCategoryId()),
                () -> assertEquals(TestData.CATEGORY_B_ID, testData.transactionB.getCategoryId()),
                () -> assertEquals(TestData.CATEGORY_C_ID, testData.transactionC.getCategoryId()),
                () -> assertEquals(TestData.LABEL_A_ID, testData.transactionA.getLabelIds().iterator().next()),
                () -> assertEquals(TestData.LABEL_B_ID, testData.transactionB.getLabelIds().iterator().next()),
                () -> assertEquals(TestData.LABEL_C_ID, testData.transactionC.getLabelIds().iterator().next()),
                () -> assertEquals(TestData.RULE_A_ID, testData.ruleA.getId()),
                () -> assertEquals(TestData.RULE_B_ID, testData.ruleB.getId()),
                () -> assertEquals(TestData.RULE_C_ID, testData.ruleC.getId()),
                () -> assertEquals(TestData.ACCOUNT_ID, testData.syncLogA.getBankAccountId()),
                () -> assertEquals(TestData.ACCOUNT_ID, testData.activityLogA.getEntityId()),
                () -> assertTrue(testData.appSettingA.getKey().endsWith("-SET-1"))
        );

        String prefix = testData.transactionA.getOriginalPayee().substring(0, 5);
        TestData sameTestData = TestData.simple(
                testInfo.getTestClass().orElseThrow().getName(),
                testInfo.getTestMethod().orElseThrow().getName());
        assertAll(
                () -> assertTrue(prefix.matches("[0-9A-Z]{5}")),
                () -> assertEquals(prefix, sameTestData.prefix),
                () -> assertEquals(prefix + "-BNK-1", testData.bankA.getName()),
                () -> assertEquals(prefix + "-ACC-1", testData.accountA.getAccountName()),
                () -> assertEquals(prefix + "-TRN-1", testData.transactionA.getOriginalPayee()),
                () -> assertEquals(prefix + "-CAT-1", testData.categoryA.getName()),
                () -> assertEquals(prefix + "-LBL-1", testData.labelA.getName()),
                () -> assertEquals(prefix + "-RUL-1", testData.ruleA.getName()),
                () -> assertEquals(prefix + "-ACT-1", testData.activityLogA.getDescription()),
                () -> assertEquals(prefix + "-SET-1", testData.appSettingA.getKey()),
                () -> assertEquals(TestData.BANK_ID, testData.accountA.getBankId()),
                () -> assertEquals(TestData.CATEGORY_A_ID, testData.ruleActionCategoryA.getCategoryId()),
                () -> assertEquals(TestData.LABEL_A_ID, testData.ruleActionLabelA.getLabelId()),
                () -> assertEquals(TestData.CATEGORY_B_ID, testData.ruleActionCategoryB.getCategoryId()),
                () -> assertEquals(TestData.LABEL_B_ID, testData.ruleActionLabelB.getLabelId()),
                () -> assertEquals(TestData.CATEGORY_C_ID, testData.ruleActionCategoryC.getCategoryId()),
                () -> assertEquals(TestData.LABEL_C_ID, testData.ruleActionLabelC.getLabelId()),
                () -> assertSame(testData.ruleConditionA, testData.ruleA.getConditions().getFirst()),
                () -> assertSame(testData.ruleActionCategoryA, testData.ruleA.getActions().getFirst()),
                () -> assertSame(testData.ruleActionLabelA, testData.ruleA.getActions().getLast())
        );
    }

    @Test
    void storesCustomizedEntityReferencesInDataRootAndReplacesExistingData(TestInfo testInfo) {
        TestData testData = testData(testInfo);
        testData.transactionA.setOriginalPayee("Customized payee");

        DataRoot root = new DataRoot();
        root.getTransactions().add(Transaction.builder().id(99L).build());
        root.getSettings().put("old", AppSetting.builder().key("old").value("old").build());

        new TestDataStorage(testData).store(root);

        assertAll(
                () -> assertEquals(1, root.getBanks().size()),
                () -> assertEquals(1, root.getAccounts().size()),
                () -> assertEquals(3, root.getTransactions().size()),
                () -> assertSame(testData.transactionA, root.getTransactions().getFirst()),
                () -> assertEquals("Customized payee", root.getTransactions().getFirst().getOriginalPayee()),
                () -> assertEquals(3, root.getCategories().size()),
                () -> assertEquals(3, root.getLabels().size()),
                () -> assertEquals(3, root.getRules().size()),
                () -> assertEquals(1, root.getSettings().size()),
                () -> assertFalse(root.getSettings().containsKey("old"))
        );
    }

    @Test
    void storesTestDataAcrossStoreRestart(TestInfo testInfo) throws Exception {
        Path storagePath = Files.createTempDirectory("test-data-storage");
        StoreManager storeManager = null;
        StoreManager reloadedStore = null;
        try {
            TestData testData = testData(testInfo);
            storeManager = new StoreManager(storagePath);

            new TestDataStorage(testData).store(storeManager);
            storeManager.shutdown();
            storeManager = null;

            reloadedStore = new StoreManager(storagePath);
            StoreManager loadedStore = reloadedStore;

            assertAll(
                    () -> assertEquals(1, loadedStore.getRoot().getBanks().size()),
                    () -> assertEquals(1, loadedStore.getRoot().getAccounts().size()),
                    () -> assertEquals(3, loadedStore.getRoot().getTransactions().size()),
                    () -> assertEquals(testData.transactionA.getOriginalPayee(),
                            loadedStore.getRoot().getTransactions().getFirst().getOriginalPayee()),
                    () -> assertEquals(3, loadedStore.getRoot().getCategories().size()),
                    () -> assertEquals(3, loadedStore.getRoot().getLabels().size()),
                    () -> assertEquals(3, loadedStore.getRoot().getRules().size()),
                    () -> assertEquals(2,
                            loadedStore.getRoot().getRules().getFirst().getActions().size()),
                    () -> assertEquals(testData.appSettingA.getValue(),
                            loadedStore.getRoot().getSettings().get(testData.appSettingA.getKey()).getValue())
            );
        } finally {
            if (reloadedStore != null) {
                reloadedStore.shutdown();
            }
            if (storeManager != null) {
                storeManager.shutdown();
            }
            deleteDirectory(storagePath);
        }
    }

    private static TestData testData(TestInfo testInfo) {
        return TestData.simple(
                testInfo.getTestClass().orElseThrow().getName(),
                testInfo.getTestMethod().orElseThrow().getName());
    }

    private static void deleteDirectory(Path directory) throws IOException {
        try (Stream<Path> paths = Files.walk(directory)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException exception) {
                    throw new UncheckedIOException(exception);
                }
            });
        } catch (UncheckedIOException exception) {
            throw exception.getCause();
        }
    }
}
