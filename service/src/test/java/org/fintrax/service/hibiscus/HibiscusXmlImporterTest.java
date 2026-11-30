package org.fintrax.service.hibiscus;

import org.fintrax.service.PersistenceService;

import org.fintrax.service.ProductionPersistence;

import org.fintrax.store.StoreManager;

import org.fintrax.model.*;

import org.fintrax.service.BankService;

import org.junit.jupiter.api.AfterEach;

import org.junit.jupiter.api.BeforeEach;

import org.junit.jupiter.api.Test;

import java.io.File;

import java.io.IOException;

import java.math.BigDecimal;

import java.nio.file.Files;

import java.nio.file.Path;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HibiscusXmlImporterTest {
    private static final String IMPORT_TEST_DATA = "/org/fintrax/service/hibiscus/hibiscus-import-test-data.xml";

    private final HibiscusXmlImportTestSupport support = new HibiscusXmlImportTestSupport();

    private Path tempDir;

    private StoreManager store;
        private PersistenceService persistence;

private BankService bankService;

    private HibiscusXmlImporter importer;

    @BeforeEach
    void setUp() throws Exception {
        tempDir = Files.createTempDirectory("fintrax-test");

        store = new StoreManager(tempDir);
        persistence = new ProductionPersistence(store);

        persistence = new ProductionPersistence(store);
        bankService = new BankService(persistence, support.noDirectoryProtocol());

        importer = new HibiscusXmlImporter(persistence, bankService);
    }

    @AfterEach
    void tearDown() throws Exception {
        persistence.shutdown();

        support.deleteTempFiles(tempDir);
    }

    @Test
    void testImportAll() {
        File xmlFile = support.loadXmlTestData(IMPORT_TEST_DATA);

        HibiscusXmlImporter.ImportResult result = importer.importFile(xmlFile, true, true);

        assertEquals(5, result.getAccountsImported());

        assertEquals(5, result.getTransactionsImported());

        assertEquals(8, result.getCategoriesImported());

        assertEquals(3, result.getRulesImported());

        assertEquals(5, result.getActivityLogsImported());
        assertEquals(store.getRoot().getTransactions().stream().map(Transaction::getId).toList(),
                result.getNewTransactionIds());

        assertEquals(5, persistence.root().getAccounts().size());

        assertEquals(5, persistence.root().getTransactions().size());

        assertEquals(8, persistence.root().getCategories().size());

        assertEquals(3, persistence.root().getRules().size());

        assertEquals(5, persistence.root().getActivityLogs().size());
    }

    @Test
    void successfulImportPersistsTheCompleteRootForRestart() {
        importer.importFile(support.loadXmlTestData(IMPORT_TEST_DATA), true, true);

        persistence.shutdown();

        store = new StoreManager(tempDir);
        persistence = new ProductionPersistence(store);

        persistence = new ProductionPersistence(store);
        assertEquals(5, persistence.root().getAccounts().size());

        assertEquals(5, persistence.root().getTransactions().size());

        assertEquals(8, persistence.root().getCategories().size());

        assertEquals(3, persistence.root().getRules().size());

        assertEquals(5, persistence.root().getActivityLogs().size());
    }

    @Test
    void reimportingWholeExportDoesNotDuplicateAccountsOrRules() {
        File xmlFile = support.loadXmlTestData(IMPORT_TEST_DATA);

        importer.importFile(xmlFile, true, true);

        BankAccount account = persistence.root().getAccounts().stream()
                .filter(candidate -> "DE89370400440532013000".equals(candidate.getIban()))
                .findFirst().orElseThrow();

        account.setAccountName("Edited account name");

        account.setBalance(new BigDecimal("999.99"));
        Rule importedRule = persistence.root().getRules().stream()
                .filter(rule -> rule.getName().equals("AGIP"))
                .findFirst().orElseThrow();

        importedRule.setName("Renamed imported rule");

        importedRule.setEnabled(false);

        HibiscusXmlImporter.ImportResult secondResult = importer.importFile(xmlFile, true, true);

        assertEquals(0, secondResult.getAccountsImported());

        assertEquals(0, secondResult.getTransactionsImported());
        assertTrue(secondResult.getNewTransactionIds().isEmpty());
        assertEquals(0, secondResult.getCategoriesImported());

        assertEquals(0, secondResult.getRulesImported());

        assertEquals(5, persistence.root().getAccounts().size());

        assertEquals(5, persistence.root().getTransactions().size());

        assertEquals(8, persistence.root().getCategories().size());

        assertEquals(3, persistence.root().getRules().size());

        assertEquals("Edited account name", account.getAccountName());

        assertEquals(new BigDecimal("999.99"), account.getBalance());

        assertEquals("Renamed imported rule", importedRule.getName());

        assertFalse(importedRule.isEnabled());
    }

    @Test
    void accountMatchingNormalizesIbanWhitespaceAndCase() throws IOException {
        String xml = Files.readString(support.loadXmlTestData(IMPORT_TEST_DATA).toPath());
        File firstImport = writeImportFile("first-import.xml", xml);
        File secondImport = writeImportFile("second-import.xml", xml.replaceFirst(
                "DE89370400440532013000", " de89 3704 0044 0532 0130 00 "));

        importer.importFile(firstImport, false, false);
        HibiscusXmlImporter.ImportResult secondResult = importer.importFile(secondImport, false, false);

        assertEquals(0, secondResult.getAccountsImported());

        assertEquals(5, persistence.root().getAccounts().size());
    }

    @Test
    void categoryMatchingIgnoresNameCase() throws IOException {
        String xml = Files.readString(support.loadXmlTestData(IMPORT_TEST_DATA).toPath());
        File firstImport = writeImportFile("category-name-case-original.xml", xml);
        File caseChangedImport = writeImportFile("category-name-case-changed.xml", xml.replaceFirst(
                "<name type=\"java.lang.String\">Auto</name>",
                "<name type=\"java.lang.String\">auto</name>"));

        importer.importFile(firstImport, true, false);

        int categoryCountAfterFirstImport = persistence.root().getCategories().size();
        HibiscusXmlImporter.ImportResult secondResult = importer.importFile(caseChangedImport, true, false);

        assertEquals(0, secondResult.getCategoriesImported());

        assertEquals(categoryCountAfterFirstImport, persistence.root().getCategories().size());
    }

    @Test
    void accountsWithoutIbanAreImportedAsNewRecords() throws IOException {
        String xml = Files.readString(support.loadXmlTestData(IMPORT_TEST_DATA).toPath());
        String withoutFirstIban = xml.replaceFirst(
                "<iban type=\"java.lang.String\">DE89370400440532013000</iban>",
                "<iban type=\"java.lang.String\"></iban>");
        File importFile = writeImportFile("without-iban.xml", withoutFirstIban);

        importer.importFile(importFile, false, false);
        HibiscusXmlImporter.ImportResult secondResult = importer.importFile(importFile, false, false);

        assertEquals(1, secondResult.getAccountsImported());

        assertEquals(6, persistence.root().getAccounts().size());
    }

    @Test
    void changedImportedRuleBehaviorCreatesNewRule() throws IOException {
        String xml = Files.readString(support.loadXmlTestData(IMPORT_TEST_DATA).toPath());
        File firstImport = writeImportFile("first-import.xml", xml);
        File changedRuleImport = writeImportFile("changed-rule-import.xml", xml.replaceFirst(
                "<pattern type=\"java.lang.String\">AGIP</pattern>",
                "<pattern type=\"java.lang.String\">AGIP UPDATED</pattern>"));

        importer.importFile(firstImport, true, true);
        HibiscusXmlImporter.ImportResult secondResult = importer.importFile(changedRuleImport, true, true);

        assertEquals(1, secondResult.getRulesImported());

        assertEquals(4, persistence.root().getRules().size());
    }

    @Test
    void commaSeparatedPatternsCreateAnyMatchRules() throws IOException {
        String xml = Files.readString(support.loadXmlTestData(IMPORT_TEST_DATA).toPath())
                .replaceFirst(
                        "<pattern type=\"java.lang.String\">AGIP</pattern>",
                        "<pattern type=\"java.lang.String\">UNICREDIT W/ TOTAL, TOTAL Service Station</pattern>");
        File xmlFile = writeImportFile("comma-separated-patterns.xml", xml);

        importer.importFile(xmlFile, true, true);

        Rule importedRule = persistence.root().getRules().stream()
                .filter(rule -> rule.getName().equals("AGIP"))
                .findFirst().orElseThrow();

        assertEquals(RuleMatchMode.ANY, importedRule.getMatchMode());

        assertEquals(2, importedRule.getConditions().size());

        assertEquals(
                List.of("UNICREDIT W/ TOTAL", "TOTAL Service Station"),
                importedRule.getConditions().stream().map(RuleCondition::getValue).toList());

        assertTrue(importedRule.getConditions().stream()
                .allMatch(condition -> condition.getMatchField() == MatchField.PAYEE_OR_PURPOSE));

        assertTrue(importedRule.getConditions().stream()
                .allMatch(condition -> condition.getOperator() == Operator.CONTAINS));
    }

    @Test
    void reimportingCommaSeparatedPatternsDoesNotDuplicateRules() throws IOException {
        String xml = Files.readString(support.loadXmlTestData(IMPORT_TEST_DATA).toPath())
                .replaceFirst(
                        "<pattern type=\"java.lang.String\">AGIP</pattern>",
                        "<pattern type=\"java.lang.String\">UNICREDIT W/ TOTAL, TOTAL Service Station</pattern>");
        File xmlFile = writeImportFile("reimport-comma-separated-patterns.xml", xml);

        importer.importFile(xmlFile, true, true);
        HibiscusXmlImporter.ImportResult secondResult = importer.importFile(xmlFile, true, true);

        assertEquals(0, secondResult.getRulesImported());

        assertEquals(3, persistence.root().getRules().size());
    }

    @Test
    void testImportWithoutCategoriesAndRules() {
        File xmlFile = support.loadXmlTestData(IMPORT_TEST_DATA);

        HibiscusXmlImporter.ImportResult result = importer.importFile(xmlFile, false, false);

        assertEquals(5, result.getAccountsImported());

        assertEquals(5, result.getTransactionsImported());

        assertEquals(0, result.getCategoriesImported());

        assertEquals(0, result.getRulesImported());

        assertEquals(5, result.getActivityLogsImported());
    }

    @Test
    void importedCategoryRulesDoNotCategorizeImportedTransactions() throws IOException {
        String xml = Files.readString(support.loadXmlTestData(IMPORT_TEST_DATA).toPath())
                .replaceFirst("VISA Test GmbH", "AGIP");
        File xmlFile = writeImportFile("transaction-matching-imported-rule.xml", xml);

        importer.importFile(xmlFile, true, true);

        Transaction importedTransaction = persistence.root().getTransactions().stream()
                .filter(transaction -> "AGIP".equals(transaction.getOriginalPayee()))
                .findFirst().orElseThrow();

        assertNull(importedTransaction.getCategoryId());

        assertTrue(persistence.root().getRules().stream().anyMatch(rule -> rule.getName().equals("AGIP")));
    }

    @Test
    void importedTransactionKeepsItsMappedHibiscusCategoryAssignment() throws IOException {
        String xml = Files.readString(support.loadXmlTestData(IMPORT_TEST_DATA).toPath());
        String transactionStart = "<object type=\"de.willuhn.jameica.hbci.server.UmsatzImpl\" id=\"1\">";

        int start = xml.indexOf(transactionStart);

        int end = xml.indexOf("</object>", start);
        String categoryAssignment = "\n    <umsatztyp_id type=\"java.lang.Integer\">2</umsatztyp_id>";
        String withCategoryAssignment = xml.substring(0, end) + categoryAssignment + xml.substring(end);
        File xmlFile = writeImportFile("assigned-transaction.xml", withCategoryAssignment);

        importer.importFile(xmlFile, true, true);

        Long importedCategoryId = persistence.root().getCategories().stream()
                .filter(category -> "Auto".equals(category.getName()))
                .map(Category::getId).findFirst().orElseThrow();
        Transaction importedTransaction = persistence.root().getTransactions().stream()
                .filter(transaction -> "VISA Test GmbH".equals(transaction.getOriginalPayee()))
                .findFirst().orElseThrow();

        assertEquals(importedCategoryId, importedTransaction.getCategoryId());
    }

    @Test
    void failedImportRollsBackAllPartialDataInMemoryAndAfterRestart() throws Exception {
        BankAccount existingAccount = BankAccount.builder().id(90L).bankName("Existing account").build();
        Category existingCategory = Category.builder().id(90L).name("Existing category").build();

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
        File xmlFile = writeImportFile("failed-import.xml", xml);

        assertThrows(IllegalArgumentException.class, () -> importer.importFile(xmlFile, true, true));

        assertEquals(List.of(existingAccount), persistence.root().getAccounts());

        assertEquals(List.of(existingCategory), persistence.root().getCategories());

        assertTrue(persistence.root().getTransactions().isEmpty());

        assertTrue(persistence.root().getRules().isEmpty());

        persistence.shutdown();

        store = new StoreManager(tempDir);
        persistence = new ProductionPersistence(store);

        persistence = new ProductionPersistence(store);
        assertEquals(List.of(existingAccount), persistence.root().getAccounts());

        assertEquals(List.of(existingCategory), persistence.root().getCategories());

        assertTrue(persistence.root().getTransactions().isEmpty());

        assertTrue(persistence.root().getRules().isEmpty());
    }

    @Test
    void testImportAccountMapping() {
        File xmlFile = support.loadXmlTestData(IMPORT_TEST_DATA);

        importer.importFile(xmlFile, true, true);

        BankAccount firstAccount = persistence.root().getAccounts().stream()
                .filter(a -> "DE89370400440532013000".equals(a.getIban()))
                .findFirst().orElse(null);

        assertNotNull(firstAccount);

        assertEquals("Testkonto SEPA", firstAccount.getAccountName());

        assertEquals("Max Mustermann", firstAccount.getAccountHolder());

        assertEquals(new BigDecimal("4.67"), firstAccount.getBalance());

        assertEquals("EUR", firstAccount.getCurrency());
        Bank importedBank = bankService.getBankForAccount(firstAccount).orElseThrow();

        assertEquals("COBADEFFXXX", importedBank.getBic());

        assertEquals(AccountType.GIRO, firstAccount.getAccountType());
    }

    @Test
    void testImportTransactionMapping() {
        File xmlFile = support.loadXmlTestData(IMPORT_TEST_DATA);

        importer.importFile(xmlFile, true, true);

        Transaction firstTx = persistence.root().getTransactions().stream()
                .filter(t -> "VISA Test GmbH".equals(t.getOriginalPayee()))
                .findFirst().orElse(null);

        assertNotNull(firstTx);

        assertEquals(new BigDecimal("-14.54"), firstTx.getAmount());

        assertNotNull(firstTx.getAccountId());

        assertTrue(firstTx.getPurpose().contains("SVWZ+NR XXXX 1024 Pforzheim"));

        assertEquals("Lastschrifteinzug", firstTx.getTransactionType());

        assertEquals("NONREF", firstTx.getCustomerReference());

        assertEquals("009500", firstTx.getPrimanota());

        assertEquals("005", firstTx.getGvCode());

        assertTrue(firstTx.isBooked());
    }

    @Test
    void importsHibiscusExtendedReferences() throws IOException {
        String xml = Files.readString(support.loadXmlTestData(IMPORT_TEST_DATA).toPath());

        xml = appendToTransaction(xml, 1, """
                <endtoendid type="java.lang.String">E2E-123</endtoendid>
                <mandateid type="java.lang.String">MANDATE-456</mandateid>
                <creditorid type="java.lang.String">CREDITOR-789</creditorid>
                """);
        File xmlFile = writeImportFile("extended-references.xml", xml);

        importer.importFile(xmlFile, false, false);

        Transaction importedTransaction = persistence.root().getTransactions().stream()
                .filter(transaction -> "VISA Test GmbH".equals(transaction.getOriginalPayee()))
                .findFirst().orElseThrow();

        assertEquals("E2E-123", importedTransaction.getEndToEndId());

        assertEquals("MANDATE-456", importedTransaction.getMandateId());

        assertEquals("CREDITOR-789", importedTransaction.getCreditorId());
    }

    @Test
    void mapsHibiscusNotBookedFlagAsABitmask() throws IOException {
        String xml = Files.readString(support.loadXmlTestData(IMPORT_TEST_DATA).toPath());

        xml = appendToTransaction(xml, 1, "<flags type=\"java.lang.Integer\">3</flags>");

        xml = appendToTransaction(xml, 2, "<flags type=\"java.lang.Integer\">1</flags>");
        File xmlFile = writeImportFile("booking-flags.xml", xml);

        importer.importFile(xmlFile, false, false);

        Transaction notBooked = persistence.root().getTransactions().stream()
                .filter(transaction -> "VISA Test GmbH".equals(transaction.getOriginalPayee()))
                .findFirst().orElseThrow();
        Transaction checked = persistence.root().getTransactions().stream()
                .filter(transaction -> "REWE Filiale".equals(transaction.getOriginalPayee()))
                .findFirst().orElseThrow();

        assertFalse(notBooked.isBooked());

        assertTrue(checked.isBooked());
    }

    @Test
    void importedPurposeJoinsAndNormalizesHibiscusPurposeFields() throws IOException {
        String xml = Files.readString(support.loadXmlTestData(IMPORT_TEST_DATA).toPath())
                .replace("<zweck type=\"java.lang.String\">SVWZ+NR XXXX 1024 Pforzheim</zweck>",
                        "<zweck type=\"java.lang.String\">EREF+1029143334409</zweck>")
                .replace("<zweck2 type=\"java.lang.String\">DEKAUFUMSATZ08.10 14.54170</zweck2>",
                        "<zweck2 type=\"java.lang.String\">MREF+5BQJ2252ACJXA</zweck2>")
                .replace("<zweck3 type=\"java.lang.String\">123456789000000000000</zweck3>",
                        """
                                <zweck3 type="java.lang.String">CRED+ABC123
                                0058
                                SVWZ+1313131313 PP.1212.
                                PP . blubi
                                z      XYZ GbR, Ihr Einkauf bei
                                blubiz\s
                                enGbR</zweck3>""".replace("CRED+ABC123\n", "CRED+ABC123\r\n"));
        File xmlFile = writeImportFile("normalized-purpose.xml", xml);

        importer.importFile(xmlFile, true, true);

        Transaction importedTransaction = persistence.root().getTransactions().stream()
                .filter(transaction -> "VISA Test GmbH".equals(transaction.getOriginalPayee()))
                .findFirst().orElseThrow();

        assertEquals("""
                        EREF+1029143334409MREF+5BQJ2252ACJXACRED+ABC1230058SVWZ+1313131313 PP.1212.PP . blubiz XYZ GbR, Ihr Einkauf beiblubiz enGbR""",
                importedTransaction.getPurpose());
    }

    @Test
    void sameChecksumIdentifiesTransactionDespiteChangedDescription() throws IOException {
        String xml = Files.readString(support.loadXmlTestData(IMPORT_TEST_DATA).toPath());
        File firstImport = writeImportFile("first-import.xml", xml);
        File secondImport = writeImportFile("second-import.xml", xml.replaceFirst(
                "<empfaenger_name type=\"java.lang.String\">VISA Test GmbH</empfaenger_name>",
                "<empfaenger_name type=\"java.lang.String\">Changed payee</empfaenger_name>"));

        importer.importFile(firstImport, false, false);
        HibiscusXmlImporter.ImportResult secondResult = importer.importFile(secondImport, false, false);

        assertEquals(0, secondResult.getTransactionsImported());

        assertEquals(5, persistence.root().getTransactions().size());
    }

    @Test
    void sameTransactionFieldsWithDifferentChecksumsAreImportedSeparately() throws IOException {
        String xml = Files.readString(support.loadXmlTestData(IMPORT_TEST_DATA).toPath());
        File firstImport = writeImportFile("first-import.xml", xml);
        File secondImport = writeImportFile("second-import.xml", xml.replaceFirst(
                "<checksum type=\"java.math.BigDecimal\">1647417865</checksum>",
                "<checksum type=\"java.math.BigDecimal\">987654321</checksum>"));

        importer.importFile(firstImport, false, false);
        HibiscusXmlImporter.ImportResult secondResult = importer.importFile(secondImport, false, false);

        assertEquals(1, secondResult.getTransactionsImported());

        assertEquals(6, persistence.root().getTransactions().size());
    }

    @Test
    void transactionsWithoutChecksumsUseNormalizedFieldsToDetectDuplicates() throws IOException {
        String xml = Files.readString(support.loadXmlTestData(IMPORT_TEST_DATA).toPath());
        String withoutFirstChecksum = xml.replaceFirst(
                "<checksum type=\"java.math.BigDecimal\">1647417865</checksum>", "");
        String changedPayee = withoutFirstChecksum.replaceFirst(
                "<empfaenger_name type=\"java.lang.String\">VISA Test GmbH</empfaenger_name>",
                "<empfaenger_name type=\"java.lang.String\">  visa   test gmbh  </empfaenger_name>");
        String changedPurpose = changedPayee.replaceFirst(
                "<zweck type=\"java.lang.String\">SVWZ\\+NR XXXX 1024 Pforzheim</zweck>",
                "<zweck type=\"java.lang.String\"> svwz+nr   xxxx 1024 pforzheim </zweck>");
        File firstImport = writeImportFile("first-import.xml", xml);
        File secondImport = writeImportFile("second-import.xml", changedPurpose);

        importer.importFile(firstImport, false, false);
        HibiscusXmlImporter.ImportResult secondResult = importer.importFile(secondImport, false, false);

        assertEquals(0, secondResult.getTransactionsImported());

        assertEquals(5, persistence.root().getTransactions().size());
    }

    @Test
    void bookingDateDistinguishesTransactionsWithoutChecksums() throws IOException {
        String xml = Files.readString(support.loadXmlTestData(IMPORT_TEST_DATA).toPath());
        String withoutFirstChecksum = xml.replaceFirst(
                "<checksum type=\"java.math.BigDecimal\">1647417865</checksum>", "");
        String changedDate = withoutFirstChecksum.replaceFirst(
                "<datum type=\"java.sql.Date\">15.03.2024 00:00:00</datum>",
                "<datum type=\"java.sql.Date\">16.03.2024 00:00:00</datum>");
        File firstImport = writeImportFile("first-import.xml", withoutFirstChecksum);
        File secondImport = writeImportFile("second-import.xml", changedDate);

        importer.importFile(firstImport, false, false);
        HibiscusXmlImporter.ImportResult secondResult = importer.importFile(secondImport, false, false);

        assertEquals(1, secondResult.getTransactionsImported());

        assertEquals(6, persistence.root().getTransactions().size());
    }

    @Test
    void sameChecksumOnDifferentAccountsDoesNotMarkTransactionsAsDuplicates() throws IOException {
        String xml = Files.readString(support.loadXmlTestData(IMPORT_TEST_DATA).toPath());
        String transactionOnAnotherAccount = xml.replaceFirst(
                "<konto_id type=\"java.lang.Integer\">1</konto_id>",
                "<konto_id type=\"java.lang.Integer\">2</konto_id>");
        File firstImport = writeImportFile("first-import.xml", xml);
        File secondImport = writeImportFile("second-import.xml", transactionOnAnotherAccount);

        importer.importFile(firstImport, false, false);
        HibiscusXmlImporter.ImportResult secondResult = importer.importFile(secondImport, false, false);

        assertEquals(1, secondResult.getTransactionsImported());

        assertEquals(6, persistence.root().getTransactions().size());
    }

    @Test
    void testImportRulesFromPatterns() {
        File xmlFile = support.loadXmlTestData(IMPORT_TEST_DATA);

        importer.importFile(xmlFile, true, true);

        assertEquals(3, persistence.root().getRules().size());

        Rule agipRule = persistence.root().getRules().stream()
                .filter(r -> r.getName().contains("AGIP"))
                .findFirst().orElse(null);

        assertNotNull(agipRule);

        assertEquals("AGIP", agipRule.getName());

        assertEquals(RuleMatchMode.ALL, agipRule.getMatchMode());

        assertEquals(1, agipRule.getConditions().size());

        assertEquals(MatchField.PAYEE_OR_PURPOSE, agipRule.getConditions().get(0).getMatchField());

        assertEquals(Operator.CONTAINS, agipRule.getConditions().get(0).getOperator());

        assertEquals("AGIP", agipRule.getConditions().get(0).getValue());

        assertEquals(1, agipRule.getActions().size());

        assertEquals(ActionType.ASSIGN_CATEGORY, agipRule.getActions().get(0).getActionType());

        Rule supermarktRule = persistence.root().getRules().stream()
                .filter(r -> r.getName().contains("Supermarkt"))
                .findFirst().orElse(null);

        assertNotNull(supermarktRule);

        assertEquals(1, supermarktRule.getConditions().size());

        assertEquals(MatchField.PAYEE_OR_PURPOSE, supermarktRule.getConditions().get(0).getMatchField());

        assertEquals(Operator.REGEX, supermarktRule.getConditions().get(0).getOperator());

        assertEquals("REWE|EDEKA|ALDI", supermarktRule.getConditions().get(0).getValue());
    }

    @Test
    void testImportSavingsAccountType() {
        File xmlFile = support.loadXmlTestData(IMPORT_TEST_DATA);

        importer.importFile(xmlFile, true, true);

        BankAccount sparkonto = persistence.root().getAccounts().stream()
                .filter(a -> "Sparkasse Sparkonto".equals(a.getAccountName()))
                .findFirst().orElse(null);

        assertNotNull(sparkonto);

        assertEquals(AccountType.SAVINGS, sparkonto.getAccountType());
    }

    private File writeImportFile(String name, String xml) throws IOException {
        Path path = tempDir.resolve(name);
        Files.writeString(path, xml);

        return path.toFile();
    }

    private String appendToTransaction(String xml, int transactionId, String fields) {
        String startTag = "<object type=\"de.willuhn.jameica.hbci.server.UmsatzImpl\" id=\""
                + transactionId + "\">";

        int start = xml.indexOf(startTag);

        int end = xml.indexOf("</object>", start);

        return xml.substring(0, end) + fields + xml.substring(end);
    }
}
