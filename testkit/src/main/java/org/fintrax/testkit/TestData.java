package org.fintrax.testkit;

import org.fintrax.model.*;

import java.math.BigInteger;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Named mutable entities for tests; references stay stable while entity fields can be customized. */
public final class TestData {
    public static final long BANK_ID = 1L;
    public static final long ACCOUNT_ID = 1L;
    public static final long TRANSACTION_A_ID = 1L;
    public static final long TRANSACTION_B_ID = 2L;
    public static final long TRANSACTION_C_ID = 3L;
    public static final long CATEGORY_A_ID = 1L;
    public static final long CATEGORY_B_ID = 2L;
    public static final long CATEGORY_C_ID = 3L;
    public static final long LABEL_A_ID = 1L;
    public static final long LABEL_B_ID = 2L;
    public static final long LABEL_C_ID = 3L;
    public static final long RULE_A_ID = 1L;
    public static final long RULE_B_ID = 2L;
    public static final long RULE_C_ID = 3L;
    public static final long RULE_CONDITION_A_ID = 1L;
    public static final long RULE_CONDITION_B_ID = 2L;
    public static final long RULE_CONDITION_C_ID = 3L;
    public static final long RULE_ACTION_CATEGORY_A_ID = 1L;
    public static final long RULE_ACTION_LABEL_A_ID = 2L;
    public static final long RULE_ACTION_CATEGORY_B_ID = 3L;
    public static final long RULE_ACTION_LABEL_B_ID = 4L;
    public static final long RULE_ACTION_CATEGORY_C_ID = 5L;
    public static final long RULE_ACTION_LABEL_C_ID = 6L;
    public static final long SYNC_LOG_A_ID = 1L;
    public static final long ACTIVITY_LOG_A_ID = 1L;

    private static final int PREFIX_LENGTH = 5;

    private static final String BANK_CODE = "BNK";
    private static final String ACCOUNT_CODE = "ACC";
    private static final String TRANSACTION_CODE = "TRN";
    private static final String CATEGORY_CODE = "CAT";
    private static final String LABEL_CODE = "LBL";
    private static final String RULE_CODE = "RUL";
    private static final String ACTIVITY_LOG_CODE = "ACT";
    private static final String SETTING_CODE = "SET";

    public final String prefix;
    public final Bank bankA;
    public final BankAccount accountA;

    public final Transaction transactionA;
    public final Transaction transactionB;
    public final Transaction transactionC;

    public final Category categoryA;
    public final Category categoryB;
    public final Category categoryC;

    public final Label labelA;
    public final Label labelB;
    public final Label labelC;

    public final Rule ruleA;
    public final Rule ruleB;
    public final Rule ruleC;

    public final RuleCondition ruleConditionA;
    public final RuleCondition ruleConditionB;
    public final RuleCondition ruleConditionC;

    public final RuleAction ruleActionCategoryA;
    public final RuleAction ruleActionLabelA;
    public final RuleAction ruleActionCategoryB;
    public final RuleAction ruleActionLabelB;
    public final RuleAction ruleActionCategoryC;
    public final RuleAction ruleActionLabelC;

    public final SyncLog syncLogA;
    public final ActivityLog activityLogA;
    public final AppSetting appSettingA;

    private TestData(String prefix) {
        this.prefix = prefix;
        LocalDateTime timestamp = LocalDateTime.of(2025, 1, 1, 12, 0);

        bankA = Bank.builder()
                .id(BANK_ID)
                .name(entityName(BANK_CODE, 1))
                .bic("EXAMDEFFXXX")
                .blz("12345678")
                .fintsServerUrl("https://bank.example/fints")
                .fintsUserId("fixture-user")
                .createdAt(timestamp)
                .updatedAt(timestamp)
                .build();

        accountA = BankAccount.builder()
                .id(ACCOUNT_ID)
                .bankId(BANK_ID)
                .iban("DE89370400440532013000")
                .accountName(entityName(ACCOUNT_CODE, 1))
                .accountHolder(entityName(ACCOUNT_CODE, 1) + " owner")
                .accountType(AccountType.GIRO)
                .createdAt(timestamp)
                .updatedAt(timestamp)
                .build();

        categoryA = category(CATEGORY_A_ID, entityName(CATEGORY_CODE, 1), timestamp);
        categoryB = category(CATEGORY_B_ID, entityName(CATEGORY_CODE, 2), timestamp);
        categoryC = category(CATEGORY_C_ID, entityName(CATEGORY_CODE, 3), timestamp);

        labelA = label(LABEL_A_ID, entityName(LABEL_CODE, 1), timestamp);
        labelB = label(LABEL_B_ID, entityName(LABEL_CODE, 2), timestamp);
        labelC = label(LABEL_C_ID, entityName(LABEL_CODE, 3), timestamp);

        transactionA = transaction(TRANSACTION_A_ID, entityName(TRANSACTION_CODE, 1),
                CATEGORY_A_ID, LABEL_A_ID, new BigDecimal("-12.34"), LocalDate.of(2025, 1, 2), timestamp);
        transactionB = transaction(TRANSACTION_B_ID, entityName(TRANSACTION_CODE, 2),
                CATEGORY_B_ID, LABEL_B_ID, new BigDecimal("-23.45"), LocalDate.of(2025, 1, 3), timestamp);
        transactionC = transaction(TRANSACTION_C_ID, entityName(TRANSACTION_CODE, 3),
                CATEGORY_C_ID, LABEL_C_ID, new BigDecimal("-34.56"), LocalDate.of(2025, 1, 4), timestamp);

        ruleConditionA = condition(RULE_CONDITION_A_ID, RULE_A_ID, transactionA.getOriginalPayee());
        ruleConditionB = condition(RULE_CONDITION_B_ID, RULE_B_ID, transactionB.getOriginalPayee());
        ruleConditionC = condition(RULE_CONDITION_C_ID, RULE_C_ID, transactionC.getOriginalPayee());

        ruleActionCategoryA = categoryAction(RULE_ACTION_CATEGORY_A_ID, RULE_A_ID, CATEGORY_A_ID);
        ruleActionLabelA = labelAction(RULE_ACTION_LABEL_A_ID, RULE_A_ID, LABEL_A_ID);
        ruleActionCategoryB = categoryAction(RULE_ACTION_CATEGORY_B_ID, RULE_B_ID, CATEGORY_B_ID);
        ruleActionLabelB = labelAction(RULE_ACTION_LABEL_B_ID, RULE_B_ID, LABEL_B_ID);
        ruleActionCategoryC = categoryAction(RULE_ACTION_CATEGORY_C_ID, RULE_C_ID, CATEGORY_C_ID);
        ruleActionLabelC = labelAction(RULE_ACTION_LABEL_C_ID, RULE_C_ID, LABEL_C_ID);

        ruleA = rule(RULE_A_ID, entityName(RULE_CODE, 1), ruleConditionA,
                ruleActionCategoryA, ruleActionLabelA, timestamp);
        ruleB = rule(RULE_B_ID, entityName(RULE_CODE, 2), ruleConditionB,
                ruleActionCategoryB, ruleActionLabelB, timestamp);
        ruleC = rule(RULE_C_ID, entityName(RULE_CODE, 3), ruleConditionC,
                ruleActionCategoryC, ruleActionLabelC, timestamp);

        syncLogA = SyncLog.builder()
                .id(SYNC_LOG_A_ID)
                .bankAccountId(ACCOUNT_ID)
                .startedAt(timestamp)
                .completedAt(timestamp)
                .status(SyncStatus.SUCCESS)
                .stage(SyncStage.COMPLETE)
                .build();

        activityLogA = ActivityLog.builder()
                .id(ACTIVITY_LOG_A_ID)
                .timestamp(timestamp)
                .action(ActivityAction.CREATE)
                .entityType(EntityType.ACCOUNT)
                .entityId(ACCOUNT_ID)
                .description(entityName(ACTIVITY_LOG_CODE, 1))
                .build();

        appSettingA = AppSetting.builder()
                .key(entityName(SETTING_CODE, 1))
                .value(entityName(SETTING_CODE, 1))
                .build();
    }

    public static TestData simple(String testClass, String methodName) {
        Objects.requireNonNull(testClass, "testClass");
        Objects.requireNonNull(methodName, "methodName");
        if (testClass.isBlank() || methodName.isBlank()) {
            throw new IllegalArgumentException("Test class and method names must not be blank");
        }
        return new TestData(hashPrefix(testClass + "#" + methodName));
    }

    private static String hashPrefix(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            BigInteger hashValue = new BigInteger(1, digest);
            BigInteger base = BigInteger.valueOf(36);
            String encoded = hashValue.mod(base.pow(PREFIX_LENGTH)).toString(36).toUpperCase(Locale.ROOT);
            return "0".repeat(PREFIX_LENGTH - encoded.length()) + encoded;
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private String entityName(String entityCode, int counter) {
        return prefix + "-" + entityCode + "-" + counter;
    }

    private static Category category(long id, String name, LocalDateTime timestamp) {
        return Category.builder()
                .id(id)
                .name(name)
                .createdAt(timestamp)
                .updatedAt(timestamp)
                .build();
    }

    private static Label label(long id, String name, LocalDateTime timestamp) {
        return Label.builder()
                .id(id)
                .name(name)
                .createdAt(timestamp)
                .build();
    }

    private static Transaction transaction(long id, String payee, long categoryId, long labelId,
                                           BigDecimal amount, LocalDate bookingDate, LocalDateTime timestamp) {
        return Transaction.builder()
                .id(id)
                .accountId(ACCOUNT_ID)
                .originalPayee(payee)
                .purpose(payee + " purpose")
                .amount(amount)
                .bookingDate(bookingDate)
                .valueDate(bookingDate)
                .categoryId(categoryId)
                .labelIds(new HashSet<>(List.of(labelId)))
                .createdAt(timestamp)
                .updatedAt(timestamp)
                .build();
    }

    private static RuleCondition condition(long id, long ruleId, String payee) {
        return RuleCondition.builder()
                .id(id)
                .ruleId(ruleId)
                .matchField(MatchField.PAYEE_OR_PURPOSE)
                .operator(Operator.CONTAINS)
                .value(payee)
                .build();
    }

    private static RuleAction categoryAction(long id, long ruleId, long categoryId) {
        return RuleAction.builder()
                .id(id)
                .ruleId(ruleId)
                .actionType(ActionType.ASSIGN_CATEGORY)
                .categoryId(categoryId)
                .build();
    }

    private static RuleAction labelAction(long id, long ruleId, long labelId) {
        return RuleAction.builder()
                .id(id)
                .ruleId(ruleId)
                .actionType(ActionType.ADD_LABEL)
                .labelId(labelId)
                .build();
    }

    private static Rule rule(long id, String name, RuleCondition condition,
                             RuleAction categoryAction, RuleAction labelAction, LocalDateTime timestamp) {
        return Rule.builder()
                .id(id)
                .name(name)
                .conditions(new ArrayList<>(List.of(condition)))
                .actions(new ArrayList<>(List.of(categoryAction, labelAction)))
                .createdAt(timestamp)
                .updatedAt(timestamp)
                .build();
    }
}
