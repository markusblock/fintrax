package org.fintrax.service;

import org.fintrax.model.*;
import org.fintrax.store.CategorySeeder;
import org.fintrax.store.DataRoot;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;

@Service
public class DemoProfileService implements ApplicationRunner {
    private final PersistenceService persistence;
    private final boolean demoMode;
    private final Clock clock;
    private final DemoSeedConfig seedConfig;
    private final String familyReference;

    @Autowired
    public DemoProfileService(PersistenceService persistence,
                             @Value("${fintrax.demo:false}") boolean demoMode) {
        this(persistence, demoMode, Clock.systemDefaultZone(), DemoSeedConfig.load());
    }

    DemoProfileService(PersistenceService persistence, boolean demoMode, Clock clock) {
        this(persistence, demoMode, clock, DemoSeedConfig.load());
    }

    DemoProfileService(PersistenceService persistence, boolean demoMode, Clock clock,
                       DemoSeedConfig seedConfig) {
        this.persistence = persistence;
        this.demoMode = demoMode;
        this.clock = clock;
        this.seedConfig = seedConfig;
        this.familyReference = "Familie " + seedConfig.getFamilyName();
    }

    @Override
    public void run(ApplicationArguments args) {
        initializeIfNeeded();
    }

    public boolean isDemoMode() {
        return demoMode;
    }

    public void initializeIfNeeded() {
        if (!demoMode) {
            return;
        }

        DataRoot root = persistence.root();
        DemoProfileState state = root.getDemoProfileState();
        if (!state.isReseedPending() && hasSeededAccountsWithoutTransactions(root)) {
            seedProfile(root, state);
            saveProfile(root);
            return;
        }
        if (state.isInitialized() && !state.isReseedPending()) {
            restoreMissingAccounts(root);
            saveProfile(root);
            return;
        }
        if (!state.isReseedPending() && hasExistingProfileData(root)) {
            state.setInitialized(true);
            saveProfile(root);
            return;
        }

        seedProfile(root, state);
        saveProfile(root);
    }

    private void saveProfile(DataRoot root) {
        persistence.save(root);
        persistence.save(root.getBanks());
        persistence.save(root.getAccounts());
    }

    private boolean hasSeededAccountsWithoutTransactions(DataRoot root) {
        if (!root.getTransactions().isEmpty() || root.getAccounts().size() != seedConfig.getAccounts().size()) {
            return false;
        }
        Set<Long> expectedAccountIds = seedConfig.getAccounts().stream()
                .map(DemoSeedConfig.AccountConfig::getId)
                .collect(java.util.stream.Collectors.toSet());
        Set<Long> existingAccountIds = root.getAccounts().stream()
                .map(BankAccount::getId)
                .collect(java.util.stream.Collectors.toSet());
        return existingAccountIds.equals(expectedAccountIds);
    }

    public FeedBatch nextBatch(BankAccount account, LocalDateTime syncTime) {
        if (!demoMode) {
            throw new IllegalStateException("Demo transaction feed is not enabled");
        }
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(syncTime, "syncTime");

        LocalDate today = LocalDate.now(clock);
        Map<Long, LocalDate> cursors = persistence.root().getDemoProfileState().getFeedCursors();
        LocalDate cursor = cursors.get(account.getId());
        if (cursor == null) {
            cursor = persistence.root().getTransactions().stream()
                    .filter(transaction -> account.getId().equals(transaction.getAccountId()))
                    .map(Transaction::getBookingDate)
                    .filter(Objects::nonNull)
                    .max(LocalDate::compareTo)
                    .orElse(today.minusDays(1));
        }
        if (!cursor.isBefore(today)) {
            return new FeedBatch(null, cursor, null, List.of());
        }

        LocalDate startDate = cursor.plusDays(1);
        Map<Long, LocalDate> pendingEnds = persistence.root().getDemoProfileState().getPendingFeedBatchEnds();
        LocalDate endDate = pendingEnds.get(account.getId());
        if (endDate == null) {
            endDate = startDate.plusDays(seedConfig.getSyncFeed().getBatchDays() - 1L);
            if (endDate.isAfter(today)) {
                endDate = today;
            }
            pendingEnds.put(account.getId(), endDate);
            try {
                persistence.save(persistence.root());
            } catch (RuntimeException exception) {
                pendingEnds.remove(account.getId());
                throw exception;
            }
        }
        LocalDate batchEndDate = endDate;

        int seed = Objects.hash(account.getId(), startDate, endDate);
        DemoSeedConfig.FeedConfig feedConfig = seedConfig.getSyncFeed();
        int transactionRange = feedConfig.getMaxTransactions() - feedConfig.getMinTransactions() + 1;
        int transactionCount = feedConfig.getMinTransactions() + Math.floorMod(seed, transactionRange);
        List<DemoSeedConfig.TransactionConfig> accountTransactions = seedConfig.getTransactions().stream()
                .filter(pattern -> account.getId().equals(accountIdFor(pattern.getAccount())))
                .filter(pattern -> !dateOptions(startDate, batchEndDate, pattern.getSchedule()).isEmpty())
                .toList();
        if (accountTransactions.isEmpty()) {
            throw new IllegalStateException("No demo transactions configured for account " + account.getId());
        }
        List<DemoSeedConfig.TransactionConfig> ruleMatchingTemplates = accountTransactions.stream()
                .filter(this::matchesSeededRule)
                .toList();
        List<Transaction> transactions = new ArrayList<>(transactionCount);
        Random random = new Random(seed);
        for (int index = 0; index < transactionCount; index++) {
            List<DemoSeedConfig.TransactionConfig> candidates = index == 0 && !ruleMatchingTemplates.isEmpty()
                    ? ruleMatchingTemplates : accountTransactions;
            DemoSeedConfig.TransactionConfig pattern = candidates.get(random.nextInt(candidates.size()));
            List<LocalDate> dates = dateOptions(startDate, endDate, pattern.getSchedule());
            LocalDate bookingDate = dates.get(random.nextInt(dates.size()));
            String checksum = "demo-feed-" + account.getId() + "-" + bookingDate + "-" + seed + "-" + index;
            transactions.add(createTransaction(pattern, account, bookingDate, syncTime, null, checksum, false,
                    Map.of(), Map.of(), new Random(Objects.hash(seed, pattern.getId(), index))));
        }
        return new FeedBatch(startDate, endDate, endDate, transactions);
    }

    private boolean matchesSeededRule(DemoSeedConfig.TransactionConfig template) {
        return seedConfig.getRules().stream().anyMatch(rule -> template.getPayees().stream()
                .anyMatch(payee -> rule.getPayeeContains().stream()
                        .anyMatch(pattern -> payee.toLowerCase(Locale.ROOT)
                                .contains(pattern.toLowerCase(Locale.ROOT)))));
    }

    public void completeBatch(Long accountId, LocalDate endDate) {
        if (!demoMode || endDate == null) {
            return;
        }
        DemoProfileState state = persistence.root().getDemoProfileState();
        LocalDate previousCursor = state.getFeedCursors().get(accountId);
        LocalDate previousPendingEnd = state.getPendingFeedBatchEnds().get(accountId);
        if (previousCursor != null && !endDate.isAfter(previousCursor)) {
            return;
        }
        state.getFeedCursors().put(accountId, endDate);
        state.getPendingFeedBatchEnds().remove(accountId);
        try {
            persistence.save(persistence.root());
        } catch (RuntimeException exception) {
            if (previousCursor == null) {
                state.getFeedCursors().remove(accountId);
            } else {
                state.getFeedCursors().put(accountId, previousCursor);
            }
            if (previousPendingEnd != null) {
                state.getPendingFeedBatchEnds().put(accountId, previousPendingEnd);
            }
            throw exception;
        }
    }

    public void scheduleReseed() {
        if (!demoMode) {
            return;
        }
        DemoProfileState state = persistence.root().getDemoProfileState();
        if (!state.isInitialized()) {
            return;
        }
        state.setReseedPending(true);
        persistence.save(persistence.root());
    }

    private void restoreMissingAccounts(DataRoot root) {
        Set<Long> existingAccountIds = root.getAccounts().stream()
                .map(BankAccount::getId)
                .collect(java.util.stream.Collectors.toSet());
        Set<Long> referencedAccountIds = root.getTransactions().stream()
                .map(Transaction::getAccountId)
                .filter(Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet());
        List<DemoSeedConfig.AccountConfig> missingAccounts = seedConfig.getAccounts().stream()
                .filter(config -> !existingAccountIds.contains(config.getId()))
                .filter(config -> referencedAccountIds.contains(config.getId()))
                .toList();
        if (missingAccounts.isEmpty()) {
            return;
        }

        DemoSeedConfig.BankConfig bankConfig = seedConfig.getBank();
        Bank bank = root.getBanks().stream()
                .filter(existing -> existing.getId().equals(bankConfig.getId()))
                .findFirst()
                .orElseGet(() -> {
                    LocalDateTime now = LocalDateTime.now(clock);
                    Bank restoredBank = Bank.builder()
                            .id(bankConfig.getId())
                            .name(bankConfig.getName())
                            .blz(bankConfig.getBlz())
                            .bic(bankConfig.getBic())
                            .comment(bankConfig.getComment())
                            .createdAt(now)
                            .updatedAt(now)
                            .build();
                    root.getBanks().add(restoredBank);
                    return restoredBank;
                });
        LocalDate today = LocalDate.now(clock);
        LocalDateTime restoredAt = LocalDateTime.now(clock);
        for (DemoSeedConfig.AccountConfig config : missingAccounts) {
            root.getAccounts().add(BankAccount.builder()
                    .id(config.getId())
                    .bankId(bank.getId())
                    .iban(config.getIban())
                    .accountName(config.getName())
                    .accountHolder(familyReference)
                    .accountType(AccountType.valueOf(config.getType()))
                    .currency(config.getCurrency())
                    .balance(new BigDecimal(config.getBalanceEur()))
                    .balanceDate(atLastMonthEnd(today))
                    .comment(config.getComment())
                    .createdAt(restoredAt)
                    .updatedAt(restoredAt)
                    .build());
        }
    }

    private void seedProfile(DataRoot root, DemoProfileState state) {
        validateSeedReferences();
        LocalDate today = LocalDate.now(clock);
        LocalDate firstMonth = today.withDayOfMonth(1).minusMonths(24);
        LocalDate lastMonth = today.withDayOfMonth(1).minusMonths(1);
        LocalDateTime seededAt = LocalDateTime.now(clock);

        root.getBanks().clear();
        root.getAccounts().clear();
        root.getTransactions().clear();
        root.getCategories().clear();
        root.getLabels().clear();
        root.getRules().clear();
        root.getSyncLogs().clear();
        root.getActivityLogs().clear();

        DemoSeedConfig.BankConfig bankConfig = seedConfig.getBank();
        Bank bank = Bank.builder()
                .id(bankConfig.getId())
                .name(bankConfig.getName())
                .blz(bankConfig.getBlz())
                .bic(bankConfig.getBic())
                .comment(bankConfig.getComment())
                .createdAt(seededAt)
                .updatedAt(seededAt)
                .build();
        root.getBanks().add(bank);

        Map<String, BankAccount> accounts = new HashMap<>();
        for (DemoSeedConfig.AccountConfig accountConfig : seedConfig.getAccounts()) {
            BankAccount account = BankAccount.builder()
                    .id(accountConfig.getId())
                    .bankId(bank.getId())
                    .iban(accountConfig.getIban())
                    .accountName(accountConfig.getName())
                    .accountHolder(familyReference)
                    .accountType(AccountType.valueOf(accountConfig.getType()))
                    .currency(accountConfig.getCurrency())
                    .balance(new BigDecimal(accountConfig.getBalanceEur()))
                    .balanceDate(atLastMonthEnd(today))
                    .comment(accountConfig.getComment())
                    .createdAt(seededAt)
                    .updatedAt(seededAt)
                    .build();
            root.getAccounts().add(account);
            accounts.put(accountConfig.getKey(), account);
        }

        new CategorySeeder().seed(root);
        Map<String, Category> categories = categoriesByPath(root);
        Map<String, Label> labels = seedLabels(root, seededAt);
        seedRules(root, categories, labels, seededAt);
        seedTransactions(root, accounts, categories, labels, firstMonth, lastMonth);

        state.getFeedCursors().clear();
        state.getPendingFeedBatchEnds().clear();
        accounts.values().forEach(account -> state.getFeedCursors().put(account.getId(),
                lastMonth.withDayOfMonth(lastMonth.lengthOfMonth())));
        state.setReseedPending(false);
        state.setInitialized(true);
    }

    private Map<String, Label> seedLabels(DataRoot root, LocalDateTime createdAt) {
        Map<String, Label> labels = new HashMap<>();
        for (DemoSeedConfig.LabelConfig labelConfig : seedConfig.getLabels()) {
            Label label = label(labelConfig.getId(), labelConfig.getName(), labelConfig.getColor(), createdAt);
            root.getLabels().add(label);
            labels.put(label.getName(), label);
        }
        return labels;
    }

    private Label label(Long id, String name, String color, LocalDateTime createdAt) {
        return Label.builder().id(id).name(name).color(color).createdAt(createdAt).build();
    }

    private void seedRules(DataRoot root, Map<String, Category> categories,
                           Map<String, Label> labels, LocalDateTime now) {
        for (DemoSeedConfig.RuleConfig ruleConfig : seedConfig.getRules()) {
            Long id = ruleConfig.getId();
            Category category = requireCategory(categories, ruleConfig.getCategory());
            Label label = requireLabel(labels, ruleConfig.getLabel());
            List<RuleCondition> conditions = ruleConfig.getPayeeContains().stream()
                    .map(pattern -> RuleCondition.builder()
                            .matchField(MatchField.PAYEE_OR_PURPOSE)
                            .operator(Operator.CONTAINS)
                            .value(pattern)
                            .build())
                    .toList();
            Rule rule = Rule.builder()
                    .id(id)
                    .name(familyText(ruleConfig.getName()))
                    .priority(id.intValue())
                    .enabled(true)
                    .matchMode(conditions.size() > 1 ? RuleMatchMode.ANY : RuleMatchMode.ALL)
                    .conditions(new ArrayList<>(conditions))
                    .actions(new ArrayList<>(List.of(
                            RuleAction.builder().actionType(ActionType.ASSIGN_CATEGORY)
                                    .categoryId(category.getId()).build(),
                            RuleAction.builder().actionType(ActionType.ADD_LABEL)
                                    .labelId(label.getId()).build())))
                    .createdAt(now)
                    .updatedAt(now)
                    .build();
            rule.getConditions().forEach(condition -> condition.setRuleId(id));
            rule.getActions().forEach(action -> action.setRuleId(id));
            root.getRules().add(rule);
        }
    }

    private void seedTransactions(DataRoot root, Map<String, BankAccount> accounts,
                                  Map<String, Category> categories, Map<String, Label> labels,
                                  LocalDate firstMonth, LocalDate lastMonth) {
        long transactionId = 1;
        LocalDate month = firstMonth;
        while (!month.isAfter(lastMonth)) {
            long monthOffset = ChronoUnit.MONTHS.between(firstMonth, month);
            for (DemoSeedConfig.TransactionConfig template : seedConfig.getTransactions()) {
                DemoSeedConfig.ScheduleConfig schedule = template.getSchedule();
                if (monthOffset % schedule.intervalMonths() != 0) {
                    continue;
                }
                BankAccount account = accounts.get(template.getAccount());
                String randomKey = template.getPairedGroup() == null
                        ? template.getId() : template.getPairedGroup();
                Random random = new Random(Objects.hash(randomKey, month, "history"));
                int occurrenceRange = schedule.getMaxOccurrences() - schedule.getMinOccurrences() + 1;
                int occurrences = schedule.getMinOccurrences() + random.nextInt(occurrenceRange);
                List<LocalDate> dates = dateOptions(month, month.withDayOfMonth(month.lengthOfMonth()), schedule);
                Collections.shuffle(dates, random);
                for (int occurrence = 0; occurrence < occurrences; occurrence++) {
                    LocalDate bookingDate = dates.get(occurrence);
                    String checksum = "demo-seed-" + transactionId;
                    LocalDateTime timestamp = bookingDate.atTime(LocalTime.NOON);
                    root.getTransactions().add(createTransaction(template, account, bookingDate, timestamp,
                            transactionId, checksum, true, categories, labels, random));
                    transactionId++;
                }
            }
            month = month.plusMonths(1);
        }
    }

    private Transaction createTransaction(DemoSeedConfig.TransactionConfig template, BankAccount account,
                                          LocalDate bookingDate, LocalDateTime timestamp, Long id, String checksum,
                                          boolean assignDemoData, Map<String, Category> categories,
                                          Map<String, Label> labels, Random random) {
        DemoSeedConfig.AmountConfig amountConfig = template.getAmountEur();
        long minimumCents = new BigDecimal(amountConfig.getMin()).movePointRight(2).longValueExact();
        long maximumCents = new BigDecimal(amountConfig.getMax()).movePointRight(2).longValueExact();
        BigDecimal amount = BigDecimal.valueOf(random.nextLong(minimumCents, maximumCents + 1), 2);
        if ("expense".equals(amountConfig.getDirection())) {
            amount = amount.negate();
        }
        HashSet<Long> labelIds = new HashSet<>();
        if (assignDemoData) {
            for (String labelName : template.getLabels()) {
                labelIds.add(requireLabel(labels, labelName).getId());
            }
        }
        String payee = choose(template.getPayees(), random);
        String purpose = familyText(choose(template.getPurposes(), random));
        return Transaction.builder()
                .id(id)
                .accountId(account.getId())
                .originalPayee(payee)
                .payeeDisplay(payee)
                .purpose(purpose)
                .amount(amount)
                .bookingDate(bookingDate)
                .valueDate(bookingDate)
                .transactionType(amount.signum() < 0 ? "DEBIT" : "CREDIT")
                .checksum(checksum)
                .categoryId(assignDemoData ? requireCategory(categories, template.getCategory()).getId() : null)
                .labelIds(labelIds)
                .booked(true)
                .createdAt(timestamp)
                .updatedAt(timestamp)
                .build();
    }

    private String choose(List<String> values, Random random) {
        return values.get(random.nextInt(values.size()));
    }

    private List<LocalDate> dateOptions(LocalDate startDate, LocalDate endDate,
                                        DemoSeedConfig.ScheduleConfig schedule) {
        List<LocalDate> dates = new ArrayList<>();
        for (LocalDate date = startDate; !date.isAfter(endDate); date = date.plusDays(1)) {
            DayOfWeek day = date.getDayOfWeek();
            if (!"weekend".equals(schedule.getDateRule())
                    || day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY) {
                dates.add(date);
            }
        }
        return dates;
    }

    private String familyText(String value) {
        return value.replace("{family}", seedConfig.getFamilyName());
    }

    private Long accountIdFor(String key) {
        return seedConfig.getAccounts().stream()
                .filter(account -> account.getKey().equals(key))
                .map(DemoSeedConfig.AccountConfig::getId)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Unknown demo account: " + key));
    }

    private Map<String, Category> categoriesByPath(DataRoot root) {
        Map<String, Category> paths = new HashMap<>();
        for (Category category : root.getCategories()) {
            if (category.getParentId() == null) {
                addCategoryPaths(category, category.getName(), root, paths);
            }
        }
        return paths;
    }

    private void validateSeedReferences() {
        DataRoot categoryRoot = new DataRoot();
        new CategorySeeder().seed(categoryRoot);
        Map<String, Category> categories = categoriesByPath(categoryRoot);
        for (DemoSeedConfig.RuleConfig rule : seedConfig.getRules()) {
            requireCategory(categories, rule.getCategory());
        }
        for (DemoSeedConfig.TransactionConfig transaction : seedConfig.getTransactions()) {
            requireCategory(categories, transaction.getCategory());
        }
    }

    private void addCategoryPaths(Category category, String path, DataRoot root, Map<String, Category> paths) {
        paths.put(path, category);
        for (Category child : root.getCategories()) {
            if (category.getId().equals(child.getParentId())) {
                addCategoryPaths(child, path + "/" + child.getName(), root, paths);
            }
        }
    }

    private Category requireCategory(Map<String, Category> categories, String path) {
        Category category = categories.get(path);
        if (category == null) {
            throw new IllegalStateException("Unknown demo category path: " + path);
        }
        return category;
    }

    private Label requireLabel(Map<String, Label> labels, String name) {
        Label label = labels.get(name);
        if (label == null) {
            throw new IllegalStateException("Unknown demo label: " + name);
        }
        return label;
    }

    private LocalDateTime atLastMonthEnd(LocalDate today) {
        return today.withDayOfMonth(1).minusDays(1).atTime(12, 0);
    }

    private boolean hasExistingProfileData(DataRoot root) {
        return !root.getBanks().isEmpty() || !root.getAccounts().isEmpty() || !root.getTransactions().isEmpty()
                || !root.getCategories().isEmpty() || !root.getLabels().isEmpty() || !root.getRules().isEmpty()
                || !root.getSyncLogs().isEmpty() || !root.getActivityLogs().isEmpty();
    }

    public record FeedBatch(LocalDate startDate, LocalDate endDate, LocalDate nextCursor,
                            List<Transaction> transactions) {
        public FeedBatch {
            transactions = List.copyOf(transactions);
        }
    }
}
