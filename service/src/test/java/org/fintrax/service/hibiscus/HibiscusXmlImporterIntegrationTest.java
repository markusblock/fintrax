package org.fintrax.service.hibiscus;

import org.fintrax.model.BankAccount;
import org.fintrax.model.Category;
import org.fintrax.service.BankService;
import org.fintrax.service.PersistenceService;
import org.fintrax.service.ProductionPersistence;
import org.fintrax.store.StoreManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HibiscusXmlImporterIntegrationTest {
    private static final String IMPORT_TEST_DATA =
            "/org/fintrax/service/hibiscus/hibiscus-import-test-data.xml";

    @TempDir
    Path tempDir;

    private final HibiscusXmlImportTestSupport support = new HibiscusXmlImportTestSupport();

    @Test
    void successfulImportPersistsTheCompleteRootForRestart() {
        PersistenceService persistence = persistence(tempDir);
        try {
            importer(persistence).importFile(support.loadXmlTestData(IMPORT_TEST_DATA), true, true);
        } finally {
            persistence.shutdown();
        }

        PersistenceService reopenedPersistence = persistence(tempDir);
        try {
            assertEquals(5, reopenedPersistence.root().getAccounts().size());
            assertEquals(5, reopenedPersistence.root().getTransactions().size());
            assertEquals(8, reopenedPersistence.root().getCategories().size());
            assertEquals(3, reopenedPersistence.root().getRules().size());
            assertEquals(5, reopenedPersistence.root().getActivityLogs().size());
        } finally {
            reopenedPersistence.shutdown();
        }
    }

    @Test
    void failedImportRollsBackAllPartialDataInMemoryAndAfterRestart() throws Exception {
        PersistenceService persistence = persistence(tempDir);
        BankAccount existingAccount = BankAccount.builder().id(90L).bankName("Existing account").build();
        Category existingCategory = Category.builder().id(90L).name("Existing category").build();
        try {
            persistence.root().getAccounts().add(existingAccount);
            persistence.root().getCategories().add(existingCategory);
            persistence.save(persistence.root().getAccounts());
            persistence.save(persistence.root().getCategories());

            String xml = """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <objects>
                      <object type="de.willuhn.jameica.hbci.server.KontoImpl" id="1">
                        <bezeichnung type="java.lang.String">Partial account</bezeichnung>
                        <saldo type="java.lang.Double">10.0</saldo>
                        <iban type="java.lang.String"></iban>
                      </object>
                      <object type="de.willuhn.jameica.hbci.server.UmsatzTypImpl" id="2">
                        <name type="java.lang.String">Imported category</name>
                      </object>
                      <object type="de.willuhn.jameica.hbci.server.UmsatzTypImpl" id="3">
                        <parent_id type="java.lang.Integer">99</parent_id>
                        <name type="java.lang.String">Orphan category</name>
                      </object>
                    </objects>
                    """;
            Path xmlFile = tempDir.resolve("failed-import.xml");
            Files.writeString(xmlFile, xml);

            assertThrows(IllegalArgumentException.class,
                    () -> importer(persistence).importFile(xmlFile.toFile(), true, true));
            assertEquals(List.of(existingAccount), persistence.root().getAccounts());
            assertEquals(List.of(existingCategory), persistence.root().getCategories());
            assertTrue(persistence.root().getTransactions().isEmpty());
            assertTrue(persistence.root().getRules().isEmpty());
        } finally {
            persistence.shutdown();
        }

        PersistenceService reopenedPersistence = persistence(tempDir);
        try {
            assertEquals(1, reopenedPersistence.root().getAccounts().size());
            assertEquals(90L, reopenedPersistence.root().getAccounts().getFirst().getId());
            assertEquals("Existing account", reopenedPersistence.root().getAccounts().getFirst().getBankName());
            assertEquals(1, reopenedPersistence.root().getCategories().size());
            assertEquals(90L, reopenedPersistence.root().getCategories().getFirst().getId());
            assertEquals("Existing category", reopenedPersistence.root().getCategories().getFirst().getName());
            assertTrue(reopenedPersistence.root().getTransactions().isEmpty());
            assertTrue(reopenedPersistence.root().getRules().isEmpty());
        } finally {
            reopenedPersistence.shutdown();
        }
    }

    private PersistenceService persistence(Path storagePath) {
        return new ProductionPersistence(new StoreManager(storagePath));
    }

    private HibiscusXmlImporter importer(PersistenceService persistence) {
        BankService bankService = new BankService(persistence, support.noDirectoryProtocol());
        return new HibiscusXmlImporter(persistence, bankService);
    }
}
