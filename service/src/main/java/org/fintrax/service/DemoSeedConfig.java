package org.fintrax.service;

import lombok.Data;
import lombok.NoArgsConstructor;
import org.fintrax.model.AccountType;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.Constructor;

import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Data
@NoArgsConstructor
public class DemoSeedConfig {
    private int version;
    private String familyName;
    private BankConfig bank;
    private List<AccountConfig> accounts;
    private List<LabelConfig> labels;
    private List<RuleConfig> rules;
    private FeedConfig syncFeed;
    private List<TransactionConfig> transactions;

    public static DemoSeedConfig load() {
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        options.setMaxAliasesForCollections(0);
        Yaml yaml = new Yaml(new Constructor(DemoSeedConfig.class, options));
        try (InputStream input = DemoSeedConfig.class.getResourceAsStream("/demo/demo-profile.yml")) {
            if (input == null) {
                throw new IllegalStateException("Demo profile YAML is missing");
            }
            DemoSeedConfig config = yaml.load(input);
            config.validate();
            return config;
        } catch (Exception exception) {
            if (exception instanceof IllegalStateException stateException) {
                throw stateException;
            }
            throw new IllegalStateException("Unable to load demo profile YAML", exception);
        }
    }

    private void validate() {
        require(version == 1, "Unsupported demo profile YAML version: " + version);
        require(familyName != null && !familyName.isBlank(), "familyName is required");
        require(bank != null && bank.getId() > 0 && notBlank(bank.getName()) && notBlank(bank.getBlz())
                        && notBlank(bank.getBic()),
                "bank is incomplete");
        require(!empty(accounts) && !empty(labels) && !empty(transactions),
                "accounts, labels, and transactions must not be empty");
        require(syncFeed != null && syncFeed.getBatchDays() > 0
                        && syncFeed.getMinTransactions() > 0
                        && syncFeed.getMinTransactions() <= syncFeed.getMaxTransactions(),
                "syncFeed has invalid batch or transaction limits");

        Set<String> accountKeys = new HashSet<>();
        Set<Long> accountIds = new HashSet<>();
        for (AccountConfig account : accounts) {
            require(account.getId() > 0 && notBlank(account.getKey()) && notBlank(account.getIban())
                            && notBlank(account.getName()) && notBlank(account.getType())
                            && notBlank(account.getCurrency()) && notBlank(account.getBalanceEur()),
                    "accounts contain an incomplete entry");
            require(accountKeys.add(account.getKey()), "Duplicate account key: " + account.getKey());
            require(accountIds.add(account.getId()), "Duplicate account ID: " + account.getId());
            AccountType.valueOf(account.getType());
            new BigDecimal(account.getBalanceEur());
        }

        Set<String> labelNames = new HashSet<>();
        Set<Long> labelIds = new HashSet<>();
        for (LabelConfig label : labels) {
            require(label.getId() > 0 && notBlank(label.getName()) && notBlank(label.getColor()),
                    "labels contain an incomplete entry");
            require(labelNames.add(label.getName()), "Duplicate label: " + label.getName());
            require(labelIds.add(label.getId()), "Duplicate label ID: " + label.getId());
        }

        require(!empty(rules), "rules must not be empty");
        Set<Long> ruleIds = new HashSet<>();
        Set<String> ruleNames = new HashSet<>();
        for (RuleConfig rule : rules) {
            require(rule.getId() > 0 && ruleIds.add(rule.getId()) && notBlank(rule.getName())
                            && ruleNames.add(rule.getName().toLowerCase(java.util.Locale.ROOT))
                            && !empty(rule.getPayeeContains()) && notBlank(rule.getCategory())
                            && labelNames.contains(rule.getLabel()),
                    "rules contain an incomplete entry");
        }

        Set<String> transactionKeys = new HashSet<>();
        for (TransactionConfig transaction : transactions) {
            require(notBlank(transaction.getId()) && transactionKeys.add(transaction.getId()),
                    "Transaction IDs must be present and unique");
            require(accountKeys.contains(transaction.getAccount()),
                    "Unknown transaction account: " + transaction.getAccount());
            require(!empty(transaction.getPayees()) && !empty(transaction.getPurposes())
                            && !empty(transaction.getLabels())
                            && notBlank(transaction.getCategory()) && transaction.getAmountEur() != null
                            && transaction.getSchedule() != null,
                    "Transaction " + transaction.getId() + " is incomplete");
            for (String label : transaction.getLabels()) {
                require(labelNames.contains(label), "Unknown transaction label: " + label);
            }
            ScheduleConfig schedule = transaction.getSchedule();
            require(Set.of("monthly", "quarterly", "yearly", "frequent", "random").contains(schedule.getType())
                            && (schedule.getDateRule() == null || Set.of("anyDay", "weekend")
                            .contains(schedule.getDateRule()))
                            && schedule.getMinOccurrences() > 0
                            && schedule.getMinOccurrences() <= schedule.getMaxOccurrences()
                            && schedule.getMaxOccurrences() <= ("weekend".equals(schedule.getDateRule()) ? 8 : 28),
                    "Transaction " + transaction.getId() + " has an invalid schedule");
            AmountConfig amount = transaction.getAmountEur();
            BigDecimal minimum = new BigDecimal(amount.getMin());
            BigDecimal maximum = new BigDecimal(amount.getMax());
            minimum.setScale(2, RoundingMode.UNNECESSARY);
            maximum.setScale(2, RoundingMode.UNNECESSARY);
            require(minimum.signum() > 0 && minimum.compareTo(maximum) <= 0
                            && ("income".equals(amount.getDirection()) || "expense".equals(amount.getDirection())),
                    "Transaction " + transaction.getId() + " has an invalid amount range");
        }

        Map<String, List<TransactionConfig>> pairedTransactions = transactions.stream()
                .filter(transaction -> notBlank(transaction.getPairedGroup()))
                .collect(Collectors.groupingBy(TransactionConfig::getPairedGroup));
        for (Map.Entry<String, List<TransactionConfig>> pair : pairedTransactions.entrySet()) {
            require(pair.getValue().size() == 2, "Paired group must contain exactly two transactions: " + pair.getKey());
            TransactionConfig first = pair.getValue().get(0);
            TransactionConfig second = pair.getValue().get(1);
            require(!first.getAccount().equals(second.getAccount())
                            && first.getSchedule().getType().equals(second.getSchedule().getType())
                            && first.getSchedule().getMinOccurrences() == second.getSchedule().getMinOccurrences()
                            && first.getSchedule().getMaxOccurrences() == second.getSchedule().getMaxOccurrences()
                            && first.getAmountEur().getMin().equals(second.getAmountEur().getMin())
                            && first.getAmountEur().getMax().equals(second.getAmountEur().getMax())
                            && !first.getAmountEur().getDirection().equals(second.getAmountEur().getDirection()),
                    "Paired group must use matching schedule/amounts and opposite directions: " + pair.getKey());
        }
    }

    private static boolean empty(List<?> values) {
        return values == null || values.isEmpty();
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }

    @Data
    @NoArgsConstructor
    public static class BankConfig {
        private long id;
        private String name;
        private String blz;
        private String bic;
        private String comment;
    }

    @Data
    @NoArgsConstructor
    public static class AccountConfig {
        private long id;
        private String key;
        private String iban;
        private String name;
        private String type;
        private String currency;
        private String balanceEur;
        private String comment;
    }

    @Data
    @NoArgsConstructor
    public static class LabelConfig {
        private long id;
        private String name;
        private String color;
    }

    @Data
    @NoArgsConstructor
    public static class RuleConfig {
        private long id;
        private String name;
        private List<String> payeeContains;
        private String category;
        private String label;
    }

    @Data
    @NoArgsConstructor
    public static class FeedConfig {
        private int batchDays;
        private int minTransactions;
        private int maxTransactions;
    }

    @Data
    @NoArgsConstructor
    public static class TransactionConfig {
        private String id;
        private String pairedGroup;
        private String account;
        private List<String> payees;
        private List<String> purposes;
        private String category;
        private List<String> labels;
        private ScheduleConfig schedule;
        private AmountConfig amountEur;
    }

    @Data
    @NoArgsConstructor
    public static class ScheduleConfig {
        private String type;
        private String dateRule;
        private int minOccurrences;
        private int maxOccurrences;

        public int intervalMonths() {
            return switch (type) {
                case "monthly", "frequent", "random" -> 1;
                case "quarterly" -> 3;
                case "yearly" -> 12;
                default -> throw new IllegalStateException("Unsupported demo schedule type: " + type);
            };
        }
    }

    @Data
    @NoArgsConstructor
    public static class AmountConfig {
        private String min;
        private String max;
        private String direction;
    }
}
