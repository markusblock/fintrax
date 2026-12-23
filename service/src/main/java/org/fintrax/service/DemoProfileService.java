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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class DemoProfileService implements ApplicationRunner {
    private static final int FEED_BATCH_DAYS = 7;
    private static final int MAX_FEED_TRANSACTIONS = 20;
    private static final String FAMILY_NAME = "Mustermann";
    private static final String FAMILY_REFERENCE = "Familie " + FAMILY_NAME;
    private static final String CITY_UTILITIES_PAYEE = "Stadtwerke Beispielstadt";
    private static final String STREAMING_PAYEE = "StreamZeit";
    private static final String FITNESS_PAYEE = "Familien-Fitness";
    private static final String GARDEN_PAYEE = "Gartenmarkt Grün";
    private static final String VACATION_PAYEE = "Familienhotel Nordsee";
    private static final String CATEGORY_SALARY = "Gehalt";
    private static final String LABEL_FAMILY = "Familie";
    private static final String LABEL_RECURRING = "Wiederkehrend";
    private static final String LABEL_VACATION = "Urlaub";
    private static final String LABEL_GARDEN = "Garten";
    private static final HistoricalPattern GARDEN_TRANSACTION = new HistoricalPattern(
            GARDEN_PAYEE, "Gartenbedarf " + FAMILY_REFERENCE, "-74.60", "Haushalt", LABEL_GARDEN, LABEL_FAMILY);
    private static final HistoricalPattern VACATION_TRANSACTION = new HistoricalPattern(
            VACATION_PAYEE, "Sommerurlaub " + FAMILY_REFERENCE, "-428.00", "Reisen", LABEL_VACATION, "Kinder");
    private static final HistoricalPattern GIRO_TRANSFER = new HistoricalPattern(
            "Dauerauftrag Sparkonto", "Sparrate " + FAMILY_REFERENCE, "-250.00", "Sparen", LABEL_RECURRING,
            LABEL_FAMILY);
    private static final HistoricalPattern SAVINGS_TRANSFER = new HistoricalPattern(
            "Familien-Girokonto", "Sparrate " + FAMILY_REFERENCE, "250.00", "Sparen", LABEL_RECURRING,
            LABEL_FAMILY);
    private static final HistoricalPattern SAVINGS_INTEREST = new HistoricalPattern(
            "Beispielbank", "Sparzinsen " + FAMILY_REFERENCE, "4.82", "Sonstige Einnahmen", LABEL_FAMILY, null);
    private static final List<FeedPattern> FEED_PATTERNS = List.of(
            new FeedPattern("BioMarkt Sonnenschein", "Einkauf " + FAMILY_REFERENCE, "-42.80"),
            new FeedPattern(CITY_UTILITIES_PAYEE, "Abschlag Strom " + FAMILY_REFERENCE, "-89.00"),
            new FeedPattern(STREAMING_PAYEE, "Monatsabo " + FAMILY_REFERENCE, "-12.99"),
            new FeedPattern(FITNESS_PAYEE, "Mitgliedschaft " + FAMILY_REFERENCE, "-34.90"),
            new FeedPattern(GARDEN_PAYEE, "Gartenbedarf " + FAMILY_REFERENCE, "-28.50"),
            new FeedPattern("Bäckerei Krume", "Wochenende " + FAMILY_REFERENCE, "-14.20"),
            new FeedPattern("Drogerie Glück", "Haushalt und Kinder " + FAMILY_REFERENCE, "-21.60"),
            new FeedPattern(VACATION_PAYEE, "Urlaub " + FAMILY_REFERENCE, "-186.00")
    );
    private static final List<HistoricalPattern> MONTHLY_PATTERNS = List.of(
            new HistoricalPattern("Mustertechnik GmbH", "Gehalt " + FAMILY_REFERENCE, "3250.00", CATEGORY_SALARY,
                    CATEGORY_SALARY, null),
            new HistoricalPattern("Hausverwaltung Lindenhof", "Miete " + FAMILY_REFERENCE, "-1120.00", "Miete",
                    LABEL_FAMILY, null),
            new HistoricalPattern(CITY_UTILITIES_PAYEE, "Abschlag Strom und Wasser", "-138.00", "Nebenkosten",
                    LABEL_RECURRING, null),
            new HistoricalPattern(STREAMING_PAYEE, "Monatsabo " + FAMILY_REFERENCE, "-12.99", "Abos",
                    LABEL_RECURRING, null),
            new HistoricalPattern("Mobilfunk Beispiel", "Familientarif", "-39.95", "Abos", LABEL_RECURRING, null),
            new HistoricalPattern(FITNESS_PAYEE, "Mitgliedschaft " + FAMILY_REFERENCE, "-34.90", "Fitness",
                    LABEL_RECURRING, null),
            new HistoricalPattern("BioMarkt Sonnenschein", "Wocheneinkauf " + FAMILY_REFERENCE, "-96.40",
                    "Lebensmittel", LABEL_FAMILY, null),
            new HistoricalPattern("Bäckerei Krume", "Brot und Brötchen", "-16.80", "Lebensmittel",
                    LABEL_FAMILY, null)
    );

    private final PersistenceService persistence;
    private final boolean demoMode;
    private final Clock clock;

    @Autowired
    public DemoProfileService(PersistenceService persistence,
                             @Value("${fintrax.demo:false}") boolean demoMode) {
        this(persistence, demoMode, Clock.systemDefaultZone());
    }

    DemoProfileService(PersistenceService persistence, boolean demoMode, Clock clock) {
        this.persistence = persistence;
        this.demoMode = demoMode;
        this.clock = clock;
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
        if (state.isInitialized() && !state.isReseedPending()) {
            return;
        }
        if (!state.isReseedPending() && hasExistingProfileData(root)) {
            state.setInitialized(true);
            persistence.save(root);
            return;
        }

        seedProfile(root, state);
        persistence.save(root);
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
            endDate = startDate.plusDays(FEED_BATCH_DAYS - 1L);
            if (endDate.isAfter(today)) {
                endDate = today;
            }
            pendingEnds.put(account.getId(), endDate);
            try {
                persistence.save(persistence.root().getDemoProfileState());
            } catch (RuntimeException exception) {
                pendingEnds.remove(account.getId());
                throw exception;
            }
        }

        long daysInBatch = ChronoUnit.DAYS.between(startDate, endDate) + 1;
        int seed = Objects.hash(account.getId(), startDate, endDate);
        int transactionCount = 1 + Math.floorMod(seed, MAX_FEED_TRANSACTIONS);
        List<Transaction> transactions = new ArrayList<>(transactionCount);
        for (int index = 0; index < transactionCount; index++) {
            int patternIndex = Math.floorMod(seed + index * 31, FEED_PATTERNS.size());
            FeedPattern pattern = FEED_PATTERNS.get(patternIndex);
            LocalDate bookingDate = startDate.plusDays(index % daysInBatch);
            transactions.add(createFeedTransaction(account, pattern, bookingDate, syncTime, index, seed));
        }
        return new FeedBatch(startDate, endDate, endDate, transactions);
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
            persistence.save(state);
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
        persistence.save(state);
    }

    private void seedProfile(DataRoot root, DemoProfileState state) {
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

        Bank bank = Bank.builder()
                .id(1L)
                .name("Beispielbank")
                .blz("12345678")
                .bic("DEMOXXXXXXX")
                .comment("Fiktives Demo-Institut; keine Online-Verbindung")
                .createdAt(seededAt)
                .updatedAt(seededAt)
                .build();
        root.getBanks().add(bank);

        BankAccount giro = BankAccount.builder()
                .id(1L)
                .bankId(bank.getId())
                .iban("DE00123456780000000001")
                .accountName("Familien-Girokonto")
                .accountHolder(FAMILY_REFERENCE)
                .accountType(AccountType.GIRO)
                .currency("EUR")
                .balance(new BigDecimal("3265.47"))
                .balanceDate(atLastMonthEnd(today))
                .comment("Fiktive Familie mit Kindern im Alter von 4 und 10 Jahren")
                .createdAt(seededAt)
                .updatedAt(seededAt)
                .build();
        BankAccount savings = BankAccount.builder()
                .id(2L)
                .bankId(bank.getId())
                .iban("DE00123456780000000002")
                .accountName("Familien-Sparkonto")
                .accountHolder(FAMILY_REFERENCE)
                .accountType(AccountType.SAVINGS)
                .currency("EUR")
                .balance(new BigDecimal("12480.00"))
                .balanceDate(atLastMonthEnd(today))
                .comment("Fiktives Sparkonto für die Familie")
                .createdAt(seededAt)
                .updatedAt(seededAt)
                .build();
        root.getAccounts().addAll(List.of(giro, savings));

        new CategorySeeder().seed(root);
        Map<String, Category> categories = root.getCategories().stream()
                .collect(Collectors.toMap(Category::getName, Function.identity()));
        Map<String, Label> labels = seedLabels(root, seededAt);
        seedRules(root, categories, labels, seededAt);
        seedTransactions(root, giro, savings, categories, labels, firstMonth, lastMonth);

        state.getFeedCursors().clear();
        state.getPendingFeedBatchEnds().clear();
        state.getFeedCursors().put(giro.getId(), lastMonth.withDayOfMonth(lastMonth.lengthOfMonth()));
        state.getFeedCursors().put(savings.getId(), lastMonth.withDayOfMonth(lastMonth.lengthOfMonth()));
        state.setReseedPending(false);
        state.setInitialized(true);
    }

    private Map<String, Label> seedLabels(DataRoot root, LocalDateTime createdAt) {
        Map<String, Label> labels = new HashMap<>();
        List.of(
                label(1L, LABEL_FAMILY, "#4385F5", createdAt),
                label(2L, LABEL_RECURRING, "#8E63CE", createdAt),
                label(3L, LABEL_VACATION, "#22A06B", createdAt),
                label(4L, LABEL_GARDEN, "#73A942", createdAt),
                label(5L, "Kinder", "#E3A008", createdAt)
        ).forEach(label -> {
            root.getLabels().add(label);
            labels.put(label.getName(), label);
        });
        return labels;
    }

    private Label label(Long id, String name, String color, LocalDateTime createdAt) {
        return Label.builder().id(id).name(name).color(color).createdAt(createdAt).build();
    }

    private void seedRules(DataRoot root, Map<String, Category> categories,
                           Map<String, Label> labels, LocalDateTime now) {
        addRule(root, 1L, "Gehalt " + FAMILY_REFERENCE, "Mustertechnik GmbH", categories.get(CATEGORY_SALARY),
                labels.get(LABEL_RECURRING), now);
        addRule(root, 2L, "Stadtwerke", CITY_UTILITIES_PAYEE, categories.get("Nebenkosten"),
                labels.get(LABEL_RECURRING), now);
        addRule(root, 3L, "Fitnessstudio", FITNESS_PAYEE, categories.get("Fitness"),
                labels.get(LABEL_RECURRING), now);
        addRule(root, 4L, "Gartenbedarf", GARDEN_PAYEE, categories.get("Haushalt"),
                labels.get(LABEL_GARDEN), now);
        addRule(root, 5L, "Familienreisen", VACATION_PAYEE, categories.get("Reisen"),
                labels.get(LABEL_VACATION), now);
        addRule(root, 6L, "Streaming-Abos", STREAMING_PAYEE, categories.get("Abos"),
                labels.get(LABEL_RECURRING), now);
    }

    private void addRule(DataRoot root, Long id, String name, String pattern,
                         Category category, Label label, LocalDateTime now) {
        Rule rule = Rule.builder()
                .id(id)
                .name(name)
                .priority(id.intValue())
                .enabled(true)
                .matchMode(RuleMatchMode.ALL)
                .conditions(new ArrayList<>(List.of(RuleCondition.builder()
                        .matchField(MatchField.PAYEE_OR_PURPOSE)
                        .operator(Operator.CONTAINS)
                        .value(pattern)
                        .build())))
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

    private void seedTransactions(DataRoot root, BankAccount giro, BankAccount savings,
                                  Map<String, Category> categories, Map<String, Label> labels,
                                  LocalDate firstMonth, LocalDate lastMonth) {
        long transactionId = 1;
        LocalDate month = firstMonth;
        while (!month.isAfter(lastMonth)) {
            int dayLimit = month.lengthOfMonth();
            for (int patternIndex = 0; patternIndex < MONTHLY_PATTERNS.size(); patternIndex++) {
                HistoricalPattern pattern = MONTHLY_PATTERNS.get(patternIndex);
                int preferredDay = switch (patternIndex) {
                    case 0 -> 28;
                    case 1 -> 2;
                    case 2 -> 5;
                    case 3 -> 8;
                    case 4 -> 10;
                    case 5 -> 12;
                    case 6 -> 16;
                    default -> 20;
                };
                LocalDate bookingDate = month.withDayOfMonth(Math.min(preferredDay, dayLimit));
                root.getTransactions().add(historicalTransaction(transactionId++, giro, pattern,
                        bookingDate, categories, labels));
            }

            if (month.getMonthValue() % 3 == 0) {
                LocalDate gardenDate = month.withDayOfMonth(Math.min(18, dayLimit));
                root.getTransactions().add(historicalTransaction(transactionId++, giro, GARDEN_TRANSACTION,
                        gardenDate, categories, labels));
            }
            if (month.getMonthValue() == 7 || month.getMonthValue() == 8) {
                LocalDate vacationDate = month.withDayOfMonth(Math.min(22, dayLimit));
                root.getTransactions().add(historicalTransaction(transactionId++, giro, VACATION_TRANSACTION,
                        vacationDate, categories, labels));
            }

            LocalDate transferDate = month.withDayOfMonth(Math.min(27, dayLimit));
            root.getTransactions().add(historicalTransaction(transactionId++, giro, GIRO_TRANSFER,
                    transferDate, categories, labels));
            root.getTransactions().add(historicalTransaction(transactionId++, savings, SAVINGS_TRANSFER,
                    transferDate, categories, labels));
            if (month.getMonthValue() % 3 == 0) {
                LocalDate interestDate = month.withDayOfMonth(Math.min(30, dayLimit));
                root.getTransactions().add(historicalTransaction(transactionId++, savings, SAVINGS_INTEREST,
                        interestDate, categories, labels));
            }
            month = month.plusMonths(1);
        }
    }

    private Transaction historicalTransaction(long id, BankAccount account, HistoricalPattern pattern,
                                              LocalDate date, Map<String, Category> categories,
                                              Map<String, Label> labels) {
        HashSet<Long> labelIds = new HashSet<>();
        addLabelId(labelIds, labels.get(pattern.firstLabel()));
        addLabelId(labelIds, labels.get(pattern.secondLabel()));
        LocalDateTime timestamp = date.atTime(LocalTime.NOON);
        return Transaction.builder()
                .id(id)
                .accountId(account.getId())
                .originalPayee(pattern.payee())
                .payeeDisplay(pattern.payee())
                .purpose(pattern.purpose())
                .amount(new BigDecimal(pattern.amount()))
                .bookingDate(date)
                .valueDate(date)
                .transactionType(new BigDecimal(pattern.amount()).signum() < 0 ? "DEBIT" : "CREDIT")
                .checksum("demo-seed-" + id)
                .categoryId(categories.get(pattern.category()).getId())
                .labelIds(labelIds)
                .booked(true)
                .createdAt(timestamp)
                .updatedAt(timestamp)
                .build();
    }

    private void addLabelId(HashSet<Long> labelIds, Label label) {
        if (label != null) {
            labelIds.add(label.getId());
        }
    }

    private Transaction createFeedTransaction(BankAccount account, FeedPattern pattern,
                                              LocalDate bookingDate, LocalDateTime syncTime,
                                              int index, int batchSeed) {
        String checksum = "demo-feed-" + account.getId() + "-" + bookingDate + "-" + batchSeed + "-" + index;
        return Transaction.builder()
                .accountId(account.getId())
                .originalPayee(pattern.payee())
                .payeeDisplay(pattern.payee())
                .purpose(pattern.purpose())
                .amount(new BigDecimal(pattern.amount()))
                .bookingDate(bookingDate)
                .valueDate(bookingDate)
                .transactionType("DEBIT")
                .checksum(checksum)
                .labelIds(new HashSet<>())
                .booked(true)
                .createdAt(syncTime)
                .updatedAt(syncTime)
                .build();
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

    private record HistoricalPattern(String payee, String purpose, String amount, String category,
                                     String firstLabel, String secondLabel) {
    }

    private record FeedPattern(String payee, String purpose, String amount) {
    }
}
