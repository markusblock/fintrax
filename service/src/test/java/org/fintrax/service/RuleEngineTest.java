package org.fintrax.service;

import org.fintrax.model.*;

import org.junit.jupiter.api.BeforeEach;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import java.time.LocalDate;

import java.util.HashSet;

import java.util.List;

import java.util.Map;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RuleEngineTest {
    private InMemoryPersistence persistence;
    private ActivityLogger activityLogger;

    private RuleEngine ruleEngine;

    private RuleService ruleService;

    private TransactionService transactionService;

    private AccountService accountService;

    private CategoryService categoryService;

    private LabelService labelService;

    @BeforeEach
    void setUp() {
        persistence = new InMemoryPersistence();
        activityLogger = new ActivityLogger(persistence);

        ruleEngine = new RuleEngine(persistence, activityLogger);

        ruleService = new RuleService(persistence, activityLogger, ruleEngine);

        transactionService = new TransactionService(persistence, activityLogger);

        accountService = new AccountService(persistence, activityLogger);

        categoryService = new CategoryService(persistence, activityLogger);

        labelService = new LabelService(persistence, activityLogger);
    }

    @Test
    void testRuleMatchesPayeeContains() {
        BankAccount account = accountService.createAccount(
                "DE89370400440532013000", null, "Bank", "User", AccountType.GIRO, null);
        Category foodCategory = categoryService.createCategory("Food", null, null);

        Rule rule = Rule.builder()
                .id(1L).name("REWE Rule").priority(1).enabled(true)
                .conditions(List.of(RuleCondition.builder()
                        .matchField(MatchField.PAYEE_NAME)
                        .operator(Operator.CONTAINS)
                        .value("REWE")
                        .build()))
                .actions(List.of(RuleAction.builder()
                        .actionType(ActionType.ASSIGN_CATEGORY)
                        .categoryId(foodCategory.getId())
                        .build()))
                .build();

        persistence.root().getRules().add(rule);

        Transaction tx = Transaction.builder()
                .accountId(account.getId())
                .originalPayee("REWE MARKT 1234 BERLIN")
                .amount(BigDecimal.valueOf(-25.50))
                .bookingDate(LocalDate.now())
                .valueDate(LocalDate.now())
                .checksum("test1")
                .build();

        transactionService.createTransaction(tx);

        ruleEngine.applyRules(tx);

        assertEquals(foodCategory.getId(), tx.getCategoryId());
    }

    @Test
    void createRuleAllocatesIdAboveDataAddedAfterServiceInitialization() {
        persistence.root().getRules().add(Rule.builder().id(10L).name("Existing").build());

        Rule created = ruleService.createRule("New", List.of(), List.of());

        assertEquals(11L, created.getId());
    }

    @Test
    void creatingRuleRejectsNameThatDiffersOnlyByCase() {
        ruleService.createRule("Travel", List.of(), List.of());

        assertThrows(IllegalArgumentException.class, () ->
                ruleService.createRule("travel", List.of(), List.of()));
    }

    @Test
    void updatingRuleRejectsNameAlreadyUsedIgnoringCase() {
        Rule first = ruleService.createRule("Travel", List.of(), List.of());
        Rule second = ruleService.createRule("Food", List.of(), List.of());
        Long secondId = second.getId();
        List<RuleCondition> conditions = List.of();
        List<RuleAction> actions = List.of();

        assertThrows(IllegalArgumentException.class, () ->
                ruleService.updateRule(secondId, "TRAVEL", conditions, actions));

        assertEquals("Food", ruleService.getRule(second.getId()).orElseThrow().getName());

        assertEquals("Travel", ruleService.getRule(first.getId()).orElseThrow().getName());
    }

    @Test
    void swappingRulePrioritiesOnlyChangesTheTwoSelectedRules() {
        Rule first = ruleService.createRule("First", List.of(), List.of());
        Rule previous = ruleService.createRule("Previous", List.of(), List.of());
        Rule selected = ruleService.createRule("Selected", List.of(), List.of());
        first.setPriority(10);
        previous.setPriority(30);
        selected.setPriority(50);
        ruleService.swapRulePriorities(previous.getId(), selected.getId());

        assertEquals(10, ruleService.getRule(first.getId()).orElseThrow().getPriority());
        assertEquals(50, ruleService.getRule(previous.getId()).orElseThrow().getPriority());
        assertEquals(30, ruleService.getRule(selected.getId()).orElseThrow().getPriority());
    }

    @Test
    void operatorOrdinalsRemainCompatibleWithPersistedRules() {
        assertEquals(0, Operator.CONTAINS.ordinal());

        assertEquals(1, Operator.REGEX.ordinal());

        assertEquals(2, Operator.EQUALS.ordinal());

        assertEquals(3, Operator.AMOUNT_RANGE.ordinal());

        assertEquals(0, MatchField.PAYEE_NAME.ordinal());

        assertEquals(1, MatchField.PURPOSE.ordinal());

        assertEquals(2, MatchField.AMOUNT.ordinal());

        assertEquals(3, MatchField.ACCOUNT.ordinal());

        assertEquals(4, MatchField.TRANSACTION_TYPE.ordinal());

        assertEquals(5, MatchField.PAYEE_OR_PURPOSE.ordinal());
    }

    @Test
    void anyMatchModeMatchesWhenOneConditionMatchesAndDefaultsToAllOtherwise() {
        BankAccount account = accountService.createAccount(
                "DE89370400440532013000", null, "Bank", "User", AccountType.GIRO, null);

        transactionService.createTransaction(Transaction.builder()
                .accountId(account.getId()).originalPayee("Corner Shop").purpose("Gift Card")
                .amount(BigDecimal.ONE).bookingDate(LocalDate.now()).valueDate(LocalDate.now()).build());

        Rule rule = ruleService.createRule("Gift purchase", List.of(
                condition(MatchField.PAYEE_NAME, Operator.CONTAINS, "not present"),
                condition(MatchField.PURPOSE, Operator.EQUALS, "GIFT CARD")), List.of(), RuleMatchMode.ANY);

        assertEquals(1, ruleEngine.countMatchingTransactions(rule));

        ruleService.updateRule(rule.getId(), "Gift purchase updated", rule.getConditions(), rule.getActions());

        assertEquals(RuleMatchMode.ANY, ruleService.getRule(rule.getId()).orElseThrow().getMatchMode());

        rule.setMatchMode(RuleMatchMode.ALL);

        assertEquals(0, ruleEngine.countMatchingTransactions(rule));

        assertEquals(RuleMatchMode.ALL, Rule.builder().build().getMatchMode());
    }

    @Test
    void textOperatorsMatchWithoutCaseSensitivity() {
        BankAccount account = accountService.createAccount(
                "DE89370400440532013000", null, "Bank", "User", AccountType.GIRO, null);

        transactionService.createTransaction(Transaction.builder()
                .accountId(account.getId()).originalPayee("Corner Shop").purpose("Gift Card")
                .amount(BigDecimal.ONE).bookingDate(LocalDate.now()).valueDate(LocalDate.now()).build());

        assertTrue(matches(MatchField.PAYEE_NAME, Operator.CONTAINS, "corner"));

        assertFalse(matches(MatchField.PAYEE_NAME, Operator.CONTAINS_NOT, "CORNER"));

        assertTrue(matches(MatchField.PAYEE_NAME, Operator.CONTAINS_NOT, "market"));

        assertTrue(matches(MatchField.PURPOSE, Operator.EQUALS, "GIFT CARD"));

        assertFalse(matches(MatchField.PURPOSE, Operator.NOT_EQUALS, "gift card"));

        assertTrue(matches(MatchField.PURPOSE, Operator.NOT_EQUALS, "salary"));

        assertTrue(matches(MatchField.PURPOSE, Operator.REGEX, "^gift card$"));

        assertFalse(matches(MatchField.PURPOSE, Operator.NOT_REGEX, "^GIFT CARD$"));

        assertTrue(matches(MatchField.PURPOSE, Operator.NOT_REGEX, "^salary$"));
    }

    @Test
    void payeeOrPurposeConditionMatchesEitherTextField() {
        BankAccount account = accountService.createAccount(
                "DE89370400440532013000", null, "Bank", "User", AccountType.GIRO, null);

        transactionService.createTransaction(Transaction.builder()
                .accountId(account.getId()).originalPayee("Corner Shop").purpose("Gift Card")
                .amount(BigDecimal.ONE).bookingDate(LocalDate.now()).valueDate(LocalDate.now()).build());

        assertTrue(matches(MatchField.PAYEE_OR_PURPOSE, Operator.CONTAINS, "corner"));

        assertTrue(matches(MatchField.PAYEE_OR_PURPOSE, Operator.CONTAINS, "gift"));

        assertFalse(matches(MatchField.PAYEE_OR_PURPOSE, Operator.CONTAINS, "salary"));

        assertFalse(matches(MatchField.PAYEE_OR_PURPOSE, Operator.CONTAINS_NOT, "gift"));

        assertTrue(matches(MatchField.PAYEE_OR_PURPOSE, Operator.CONTAINS_NOT, "salary"));
    }

    @Test
    void purposeRulesMatchDisplayPurposeAndPreviewDisplaysIt() {
        BankAccount account = accountService.createAccount(
                "DE89370400440532013000", null, "Corner Bank", "User", AccountType.GIRO, null);
        Transaction transaction = transactionService.createTransaction(Transaction.builder()
                .accountId(account.getId()).originalPayee("Unrelated payee")
                .purpose("EREF+private-reference SVWZ+Invoice 42 for repairs")
                .amount(BigDecimal.ONE).bookingDate(LocalDate.now()).valueDate(LocalDate.now()).build());
        Rule rule = ruleService.createRule("Invoice purpose", List.of(
                condition(MatchField.PURPOSE, Operator.CONTAINS, "invoice 42")), List.of());

        assertEquals(1, ruleEngine.countMatchingTransactions(rule));
        assertFalse(matches(MatchField.PURPOSE, Operator.CONTAINS, "private-reference"));
        assertEquals("Invoice 42 for repairs", transaction.displayPurpose());
        assertEquals("Invoice 42 for repairs",
                ruleEngine.previewRules(false).matchingTransactions().getFirst().purpose());
    }

    @Test
    void payeeOrPurposeConditionAssignsCategoryWhenEitherTextFieldMatches() {
        BankAccount account = accountService.createAccount(
                "DE89370400440532013000", null, "Bank", "User", AccountType.GIRO, null);
        Category category = categoryService.createCategory("Matching category", null, null);

        persistence.root().getRules().add(Rule.builder().id(1L).name("Combined match")
                .priority(1).enabled(true)
                .conditions(List.of(condition(MatchField.PAYEE_OR_PURPOSE, Operator.REGEX, ".*needle.*")))
                .actions(List.of(RuleAction.builder().actionType(ActionType.ASSIGN_CATEGORY)
                        .categoryId(category.getId()).build()))
                .build());

        Transaction payeeMatch = transactionService.createTransaction(Transaction.builder()
                .accountId(account.getId()).originalPayee("Payee needle")
                .amount(BigDecimal.ONE).bookingDate(LocalDate.now()).valueDate(LocalDate.now()).build());
        Transaction purposeMatch = transactionService.createTransaction(Transaction.builder()
                .accountId(account.getId()).originalPayee("Unrelated payee").purpose("Purpose needle")
                .amount(BigDecimal.ONE).bookingDate(LocalDate.now()).valueDate(LocalDate.now()).build());

        ruleEngine.applyRules(payeeMatch);

        ruleEngine.applyRules(purposeMatch);

        assertEquals(category.getId(), payeeMatch.getCategoryId());

        assertEquals(category.getId(), purposeMatch.getCategoryId());
    }

    @Test
    void ruleServiceRejectsInvalidRegularExpressions() {
        RuleCondition invalidRegex = condition(MatchField.PURPOSE, Operator.REGEX, "[");
        List<RuleCondition> conditions = List.of(invalidRegex);
        List<RuleAction> actions = List.of();

        assertThrows(IllegalArgumentException.class,
                () -> ruleService.createRule("Invalid regex", conditions, actions));

        assertTrue(persistence.root().getRules().isEmpty());
    }

    @Test
    void testRuleMatchesAmountRange() {
        BankAccount account = accountService.createAccount(
                "DE89370400440532013000", null, "Bank", "User", AccountType.GIRO, null);
        Label expensiveLabel = labelService.createLabel("Expensive", "#FF0000", null);

        Rule rule = Rule.builder()
                .id(1L).name("Big Purchase").priority(1).enabled(true)
                .conditions(List.of(RuleCondition.builder()
                        .matchField(MatchField.AMOUNT)
                        .operator(Operator.AMOUNT_RANGE)
                        .amountMin(BigDecimal.valueOf(-1000))
                        .amountMax(BigDecimal.valueOf(-100))
                        .build()))
                .actions(List.of(RuleAction.builder()
                        .actionType(ActionType.ADD_LABEL)
                        .labelId(expensiveLabel.getId())
                        .build()))
                .build();

        persistence.root().getRules().add(rule);

        Transaction tx = Transaction.builder()
                .accountId(account.getId())
                .originalPayee("Electronics Store")
                .amount(BigDecimal.valueOf(-250.00))
                .bookingDate(LocalDate.now())
                .valueDate(LocalDate.now())
                .checksum("test2")
                .build();

        transactionService.createTransaction(tx);

        ruleEngine.applyRules(tx);

        assertTrue(tx.getLabelIds().contains(expensiveLabel.getId()));
    }

    @Test
    void testFirstMatchWins() {
        BankAccount account = accountService.createAccount(
                "DE89370400440532013000", null, "Bank", "User", AccountType.GIRO, null);
        Category cat1 = categoryService.createCategory("Cat1", null, null);
        Category cat2 = categoryService.createCategory("Cat2", null, null);

        Rule rule1 = Rule.builder()
                .id(1L).name("Rule 1").priority(1).enabled(true)
                .conditions(List.of(RuleCondition.builder()
                        .matchField(MatchField.PAYEE_NAME)
                        .operator(Operator.CONTAINS)
                        .value("REWE")
                        .build()))
                .actions(List.of(RuleAction.builder()
                        .actionType(ActionType.ASSIGN_CATEGORY)
                        .categoryId(cat1.getId())
                        .build()))
                .build();

        Rule rule2 = Rule.builder()
                .id(2L).name("Rule 2").priority(2).enabled(true)
                .conditions(List.of(RuleCondition.builder()
                        .matchField(MatchField.PAYEE_NAME)
                        .operator(Operator.CONTAINS)
                        .value("REWE")
                        .build()))
                .actions(List.of(RuleAction.builder()
                        .actionType(ActionType.ASSIGN_CATEGORY)
                        .categoryId(cat2.getId())
                        .build()))
                .build();

        persistence.root().getRules().addAll(List.of(rule1, rule2));

        Transaction tx = Transaction.builder()
                .accountId(account.getId())
                .originalPayee("REWE MARKT")
                .amount(BigDecimal.valueOf(-10.00))
                .bookingDate(LocalDate.now())
                .valueDate(LocalDate.now())
                .checksum("test3")
                .build();

        transactionService.createTransaction(tx);

        ruleEngine.applyRules(tx);

        assertEquals(cat1.getId(), tx.getCategoryId());
    }

    @Test
    void testPreviewRule() {
        BankAccount account = accountService.createAccount(
                "DE89370400440532013000", null, "Bank", "User", AccountType.GIRO, null);

        transactionService.createTransaction(Transaction.builder()
                .accountId(account.getId()).originalPayee("REWE A").amount(BigDecimal.ONE)
                .bookingDate(LocalDate.now()).valueDate(LocalDate.now()).checksum("c1").build());

        transactionService.createTransaction(Transaction.builder()
                .accountId(account.getId()).originalPayee("REWE B").amount(BigDecimal.ONE)
                .bookingDate(LocalDate.now()).valueDate(LocalDate.now()).checksum("c2").build());

        transactionService.createTransaction(Transaction.builder()
                .accountId(account.getId()).originalPayee("Shell").amount(BigDecimal.ONE)
                .bookingDate(LocalDate.now()).valueDate(LocalDate.now()).checksum("c3").build());

        Rule rule = Rule.builder()
                .id(1L).name("REWE").priority(1).enabled(true)
                .conditions(List.of(RuleCondition.builder()
                        .matchField(MatchField.PAYEE_NAME)
                        .operator(Operator.CONTAINS)
                        .value("REWE")
                        .build()))
                .actions(List.of())
                .build();

        assertEquals(2, ruleEngine.countMatchingTransactions(rule));
    }

    @Test
    void matchSummaryCountsMatchingTransactionsAndUniqueOverlapsAcrossAllRules() {
        BankAccount account = accountService.createAccount(
                "DE89370400440532013000", null, "Bank", "User", AccountType.GIRO, null);
        Rule selectedRule = rule(1L, "Selected", 1, true, "SHOP", List.of());
        Rule enabledOverlap = rule(2L, "Enabled overlap", 2, true, "MARKET", List.of());
        Rule disabledOverlap = rule(3L, "Disabled overlap", 3, false, "SHOP", List.of());

        persistence.root().getRules().addAll(List.of(selectedRule, enabledOverlap, disabledOverlap));
        Transaction firstTransaction = transactionService.createTransaction(Transaction.builder().accountId(account.getId())
                .originalPayee("SHOP MARKET").amount(BigDecimal.ONE)
                .bookingDate(LocalDate.now()).valueDate(LocalDate.now()).build());
        Transaction secondTransaction = transactionService.createTransaction(Transaction.builder().accountId(account.getId())
                .originalPayee("SHOP ONLINE").amount(BigDecimal.ONE)
                .bookingDate(LocalDate.now()).valueDate(LocalDate.now()).build());

        transactionService.createTransaction(Transaction.builder().accountId(account.getId())
                .originalPayee("GROCERY").amount(BigDecimal.ONE)
                .bookingDate(LocalDate.now()).valueDate(LocalDate.now()).build());

        RuleMatchSummary summary = ruleService.getMatchSummary(selectedRule.getId());

        assertEquals(2, summary.matchingTransactionCount());

        assertEquals(2, summary.conflictingTransactionCount());

        assertEquals(List.of(
                new RuleMatchSummary.MatchingRule("Enabled overlap", 2),
                new RuleMatchSummary.MatchingRule("Disabled overlap", 3)), summary.conflictingRules());
        Map<Long, List<RuleMatchSummary.MatchingRule>> matchingRules =
                ruleService.getMatchingRulesForTransactions(List.of(firstTransaction.getId(), secondTransaction.getId()));

        assertEquals(List.of(
                new RuleMatchSummary.MatchingRule("Selected", 1),
                new RuleMatchSummary.MatchingRule("Enabled overlap", 2),
                new RuleMatchSummary.MatchingRule("Disabled overlap", 3)),
                matchingRules.get(firstTransaction.getId()));

        assertEquals(List.of(
                new RuleMatchSummary.MatchingRule("Selected", 1),
                new RuleMatchSummary.MatchingRule("Disabled overlap", 3)),
                matchingRules.get(secondTransaction.getId()));
    }

    @Test
    void matchSummaryReportsZeroForEmptyMatchesAndNoOverlaps() {
        BankAccount account = accountService.createAccount(
                "DE89370400440532013000", null, "Bank", "User", AccountType.GIRO, null);
        Rule selectedRule = rule(1L, "Selected", 1, true, "UNKNOWN", List.of());

        persistence.root().getRules().add(selectedRule);

        transactionService.createTransaction(Transaction.builder().accountId(account.getId())
                .originalPayee("SHOP").amount(BigDecimal.ONE)
                .bookingDate(LocalDate.now()).valueDate(LocalDate.now()).build());

        RuleMatchSummary summary = ruleService.getMatchSummary(selectedRule.getId());

        assertEquals(0, summary.matchingTransactionCount());

        assertEquals(0, summary.conflictingTransactionCount());
    }

    @Test
    void testDisabledRuleSkipped() {
        BankAccount account = accountService.createAccount(
                "DE89370400440532013000", null, "Bank", "User", AccountType.GIRO, null);
        Category cat = categoryService.createCategory("Cat", null, null);

        Rule rule = Rule.builder()
                .id(1L).name("Disabled").priority(1).enabled(false)
                .conditions(List.of(RuleCondition.builder()
                        .matchField(MatchField.PAYEE_NAME)
                        .operator(Operator.CONTAINS)
                        .value("REWE")
                        .build()))
                .actions(List.of(RuleAction.builder()
                        .actionType(ActionType.ASSIGN_CATEGORY)
                        .categoryId(cat.getId())
                        .build()))
                .build();

        persistence.root().getRules().add(rule);

        Transaction tx = Transaction.builder()
                .accountId(account.getId())
                .originalPayee("REWE MARKT")
                .amount(BigDecimal.valueOf(-10.00))
                .bookingDate(LocalDate.now())
                .valueDate(LocalDate.now())
                .checksum("test4")
                .build();

        transactionService.createTransaction(tx);

        ruleEngine.applyRules(tx);

        assertNull(tx.getCategoryId());
    }

    @Test
    void legacyRuleNoteActionDoesNotChangeTransactionNote() {
        BankAccount account = accountService.createAccount(
                "DE89370400440532013000", null, "Bank", "User", AccountType.GIRO, null);
        Rule legacyRule = Rule.builder().id(1L).name("Legacy note rule").priority(1).enabled(true)
                .conditions(List.of(RuleCondition.builder().matchField(MatchField.PAYEE_NAME)
                        .operator(Operator.CONTAINS).value("SHOP").build()))
                .actions(List.of(RuleAction.builder().actionType(ActionType.SET_NOTE)
                        .note("Automatic note").build())).build();

        persistence.root().getRules().add(legacyRule);
        Transaction transaction = transactionService.createTransaction(Transaction.builder()
                .accountId(account.getId()).originalPayee("SHOP").amount(BigDecimal.ONE)
                .bookingDate(LocalDate.now()).valueDate(LocalDate.now()).note("Manual note").build());

        ruleEngine.applyRules(transaction);

        assertEquals("Manual note", transaction.getNote());
    }

    @Test
    void rulesCannotBeCreatedWithNoteActions() {
        RuleCondition condition = RuleCondition.builder().matchField(MatchField.PAYEE_NAME)
                .operator(Operator.CONTAINS).value("SHOP").build();
        RuleAction noteAction = RuleAction.builder().actionType(ActionType.SET_NOTE)
                .note("Rule note").build();

        assertThrows(IllegalArgumentException.class,
                () -> ruleService.createRule("No notes", List.of(condition), List.of(noteAction)));

        assertTrue(persistence.root().getRules().isEmpty());

    }

    @Test
    void previewRulesCombinesMatchingRuleActionsWithoutSavingChanges() {
        BankAccount account = accountService.createAccount(
                "DE89370400440532013000", null, "Bank", "User", AccountType.GIRO, null);
        Category currentCategory = categoryService.createCategory("Current", null, null);
        Category proposedCategory = categoryService.createCategory("Proposed", null, null);
        Label existingLabel = labelService.createLabel("Existing", null, null);
        Label firstLabel = labelService.createLabel("First", null, null);
        Label secondLabel = labelService.createLabel("Second", null, null);
        Label disabledLabel = labelService.createLabel("Disabled", null, null);

        Rule firstRule = rule(1L, "First rule", 1, true, "SHOP", List.of(
                RuleAction.builder().actionType(ActionType.ASSIGN_CATEGORY)
                        .categoryId(proposedCategory.getId()).build(),
                RuleAction.builder().actionType(ActionType.SET_NOTE).note("Reviewed note").build(),
                RuleAction.builder().actionType(ActionType.ADD_LABEL).labelId(firstLabel.getId()).build()));
        Rule secondRule = rule(2L, "Second rule", 2, true, "SHOP", List.of(
                RuleAction.builder().actionType(ActionType.ADD_LABEL).labelId(secondLabel.getId()).build(),
                RuleAction.builder().actionType(ActionType.ADD_LABEL).labelId(firstLabel.getId()).build()));
        Rule disabledRule = rule(3L, "Disabled rule", 0, false, "SHOP", List.of(
                RuleAction.builder().actionType(ActionType.ADD_LABEL).labelId(disabledLabel.getId()).build()));

        persistence.root().getRules().addAll(List.of(firstRule, secondRule, disabledRule));

        LocalDate bookingDate = LocalDate.of(2025, 2, 1);
        LocalDate valueDate = bookingDate.plusDays(3);
        Transaction transaction = transactionService.createTransaction(Transaction.builder()
                .accountId(account.getId()).originalPayee("SHOP purchase").amount(BigDecimal.ONE)
                .bookingDate(bookingDate).valueDate(valueDate)
                .categoryId(currentCategory.getId()).labelIds(new HashSet<>(Set.of(existingLabel.getId())))
                .note("Existing note").build());

        RuleApplicationPreview preview = ruleEngine.previewRules(true);

        assertEquals(1, preview.matchingTransactions().size());
        TransactionRulePreview row = preview.matchingTransactions().get(0);

        assertEquals(bookingDate, row.bookingDate());

        assertEquals(valueDate, row.valueDate());

        assertEquals(currentCategory.getId(), row.proposedCategoryId());

        assertEquals(Set.of(existingLabel.getId(), firstLabel.getId(), secondLabel.getId()), row.proposedLabelIds());

        assertFalse(row.proposedLabelIds().contains(disabledLabel.getId()));

        assertEquals("Existing note", row.proposedNote());

        assertEquals(List.of("First rule", "Second rule"), row.matchedRuleNames());

        assertTrue(row.hasChanges());

        assertEquals(currentCategory.getId(), transaction.getCategoryId());

        assertEquals(Set.of(existingLabel.getId()), transaction.getLabelIds());

        assertEquals("Existing note", transaction.getNote());

        RuleApplicationPreview replacementPreview = ruleEngine.previewRules(false);

        assertEquals(proposedCategory.getId(), replacementPreview.matchingTransactions().get(0).proposedCategoryId());
    }

    @Test
    void applyingReviewedRulesPersistsOnlyReviewedChanges() {
        BankAccount account = accountService.createAccount(
                "DE89370400440532013000", null, "Bank", "User", AccountType.GIRO, null);
        Category category = categoryService.createCategory("Food", null, null);
        Rule rule = rule(1L, "Food rule", 1, true, "MARKET", List.of(
                RuleAction.builder().actionType(ActionType.ASSIGN_CATEGORY).categoryId(category.getId()).build()));

        persistence.root().getRules().add(rule);
        Transaction transaction = transactionService.createTransaction(Transaction.builder()
                .accountId(account.getId()).originalPayee("MARKET").amount(BigDecimal.ONE)
                .bookingDate(LocalDate.now()).valueDate(LocalDate.now()).build());

        RuleApplicationPreview preview = ruleEngine.previewRules(true);

        assertNull(transactionService.getTransaction(transaction.getId()).orElseThrow().getCategoryId());

        ruleEngine.applyReviewedRules(preview);

        assertEquals(category.getId(), transactionService.getTransaction(transaction.getId()).orElseThrow().getCategoryId());
    }

    @Test
    void previewCountsMatchingTransactionsThatNeedNoChanges() {
        BankAccount account = accountService.createAccount(
                "DE89370400440532013000", null, "Bank", "User", AccountType.GIRO, null);
        Category category = categoryService.createCategory("Already assigned", null, null);

        persistence.root().getRules().add(rule(1L, "Existing category", 1, true, "SHOP", List.of(
                RuleAction.builder().actionType(ActionType.ASSIGN_CATEGORY).categoryId(category.getId()).build())));

        transactionService.createTransaction(Transaction.builder()
                .accountId(account.getId()).originalPayee("SHOP").amount(BigDecimal.ONE)
                .bookingDate(LocalDate.now()).valueDate(LocalDate.now()).categoryId(category.getId()).build());

        RuleApplicationPreview preview = ruleEngine.previewRules(true);

        assertEquals(1, preview.matchingTransactions().size());

        assertEquals(1, preview.matchingTransactionsWithoutChanges());

        assertTrue(preview.transactionsWithChanges().isEmpty());
    }

    @Test
    void previewSingleRuleProposesOnlySelectedRuleActionsButShowsOverlaps() {
        BankAccount account = accountService.createAccount(
                "DE89370400440532013000", null, "Bank", "User", AccountType.GIRO, null);
        Category higherPriorityCategory = categoryService.createCategory("Higher priority", null, null);
        Category selectedCategory = categoryService.createCategory("Selected", null, null);
        Label higherPriorityLabel = labelService.createLabel("Higher label", null, null);
        Label selectedLabel = labelService.createLabel("Selected label", null, null);
        Rule higherPriorityRule = rule(1L, "Higher priority", 1, true, "SHOP", List.of(
                RuleAction.builder().actionType(ActionType.ASSIGN_CATEGORY)
                        .categoryId(higherPriorityCategory.getId()).build(),
                RuleAction.builder().actionType(ActionType.SET_NOTE).note("Higher note").build(),
                RuleAction.builder().actionType(ActionType.ADD_LABEL).labelId(higherPriorityLabel.getId()).build()));
        Rule selectedRule = rule(2L, "Selected rule", 2, true, "SHOP", List.of(
                RuleAction.builder().actionType(ActionType.ASSIGN_CATEGORY)
                        .categoryId(selectedCategory.getId()).build(),
                RuleAction.builder().actionType(ActionType.SET_NOTE).note("Selected note").build(),
                RuleAction.builder().actionType(ActionType.ADD_LABEL).labelId(selectedLabel.getId()).build()));

        persistence.root().getRules().addAll(List.of(higherPriorityRule, selectedRule));

        transactionService.createTransaction(Transaction.builder()
                .accountId(account.getId()).originalPayee("SHOP").amount(BigDecimal.ONE)
                .bookingDate(LocalDate.now()).valueDate(LocalDate.now()).note("Manual note").build());

        RuleApplicationPreview preview = ruleEngine.previewSingleRule(selectedRule.getId(), false);

        TransactionRulePreview row = preview.transactionsWithChanges().get(0);

        assertEquals(selectedCategory.getId(), row.proposedCategoryId());

        assertEquals("Manual note", row.proposedNote());

        assertEquals(Set.of(selectedLabel.getId()), row.proposedLabelIds());

        assertEquals(List.of("Higher priority", "Selected rule"), row.matchedRuleNames());

        assertFalse(row.proposedLabelIds().contains(higherPriorityLabel.getId()));
    }

    @Test
    void disabledRuleCannotBePreviewedForApplication() {
        persistence.root().getRules().add(rule(1L, "Disabled", 1, false, "SHOP", List.of()));

        assertThrows(IllegalArgumentException.class, () -> ruleEngine.previewSingleRule(1L, false));
    }

    private Rule rule(Long id, String name, int priority, boolean enabled, String payee, List<RuleAction> actions) {
        return Rule.builder().id(id).name(name).priority(priority).enabled(enabled)
                .conditions(List.of(RuleCondition.builder().matchField(MatchField.PAYEE_NAME)
                        .operator(Operator.CONTAINS).value(payee).build()))
                .actions(actions).build();
    }

    private RuleCondition condition(MatchField field, Operator operator, String value) {
        return RuleCondition.builder().matchField(field).operator(operator).value(value).build();
    }

    private boolean matches(MatchField field, Operator operator, String value) {
        Rule rule = Rule.builder().id(1L).name("text match").priority(1).enabled(true)
                .conditions(List.of(condition(field, operator, value))).build();

        return ruleEngine.countMatchingTransactions(rule) > 0;
    }
}
