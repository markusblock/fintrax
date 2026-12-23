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
    private static final String FAMILY_NAME = "Familie Beispiel";
    private static final List<FeedPattern> FEED_PATTERNS = List.of(
            new FeedPattern("BioMarkt Sonnenschein", "Einkauf Familie Beispiel", "-42.80"),
            new FeedPattern("Stadtwerke Beispielstadt", "Abschlag Strom Familie Beispiel", "-89.00"),
            new FeedPattern("StreamZeit", "Monatsabo Familie Beispiel", "-12.99"),
            new FeedPattern("Familien-Fitness", "Mitgliedschaft Familie Beispiel", "-34.90"),
            new FeedPattern("Gartenmarkt Grün", "Gartenbedarf Familie Beispiel", "-28.50"),
            new FeedPattern("Bäckerei Krume", "Wochenende Familie Beispiel", "-14.20"),
            new FeedPattern("Drogerie Glück", "Haushalt und Kinder Familie Beispiel", "-21.60"),
            new FeedPattern("Familienhotel Nordsee", "Urlaub Familie Beispiel", "-186.00")
    );
    private static final List<HistoricalPattern> MONTHLY_PATTERNS = List.of(
            new HistoricalPattern("Mustertechnik GmbH", "Gehalt Familie Beispiel", "3250.00", "Gehalt", "Gehalt"),
            new HistoricalPattern("Hausverwaltung Lindenhof", "Miete Familie Beispiel", "-1120.00", "Miete", "Familie"),
            new HistoricalPattern("Stadtwerke Beispielstadt", "Abschlag Strom und Wasser", "-138.00", "Nebenkosten", "Wiederkehrend"),
            new HistoricalPattern("StreamZeit", "Monatsabo Familie Beispiel", "-12.99", "Abos", "Wiederkehrend"),
            new HistoricalPattern("Mobilfunk Beispiel", "Familientarif", "-39.95", "Abos", "Wiederkehrend"),
            new HistoricalPattern("Familien-Fitness", "Mitgliedschaft Familie Beispiel", "-34.90", "Fitness", "Wiederkehrend"),
            new HistoricalPattern("BioMarkt Sonnenschein", "Wocheneinkauf Familie Beispiel", "-96.40", "Lebensmittel", "Familie"),
            new HistoricalPattern("Bäckerei Krume", "Brot und Brötchen", "-16.80", "Lebensmittel", "Familie")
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
                .accountHolder(FAMILY_NAME)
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
                .accountHolder(FAMILY_NAME)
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
                label(1L, "Familie", "#4385F5", createdAt),
                label(2L, "Wiederkehrend", "#8E63CE", createdAt),
                label(3L, "Urlaub", "#22A06B", createdAt),
                label(4L, "Garten", "#73A942", createdAt),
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
        addRule(root, 1L, "Gehalt Familie Beispiel", "Mustertechnik GmbH", categories.get("Gehalt"),
                labels.get("Wiederkehrend"), now);
        addRule(root, 2L, "Stadtwerke", "Stadtwerke Beispielstadt", categories.get("Nebenkosten"),
                labels.get("Wiederkehrend"), now);
        addRule(root, 3L, "Fitnessstudio", "Familien-Fitness", categories.get("Fitness"),
                labels.get("Wiederkehrend"), now);
        addRule(root, 4L, "Gartenbedarf", "Gartenmarkt Grün", categories.get("Haushalt"),
                labels.get("Garten"), now);
        addRule(root, 5L, "Familienreisen", "Familienhotel Nordsee", categories.get("Reisen"),
                labels.get("Urlaub"), now);
        addRule(root, 6L, "Streaming-Abos", "StreamZeit", categories.get("Abos"),
                labels.get("Wiederkehrend"), now);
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
                root.getTransactions().add(historicalTransaction(transactionId++, giro, pattern.payee(),
                        pattern.purpose(), pattern.amount(), bookingDate, categories.get(pattern.category()),
                        labels.get(pattern.label()), null));
            }

            if (month.getMonthValue() % 3 == 0) {
                LocalDate gardenDate = month.withDayOfMonth(Math.min(18, dayLimit));
                root.getTransactions().add(historicalTransaction(transactionId++, giro,
                        "Gartenmarkt Grün", "Gartenbedarf Familie Beispiel", "-74.60", gardenDate,
                        categories.get("Haushalt"), labels.get("Garten"), labels.get("Familie")));
            }
            if (month.getMonthValue() == 7 || month.getMonthValue() == 8) {
                LocalDate vacationDate = month.withDayOfMonth(Math.min(22, dayLimit));
                root.getTransactions().add(historicalTransaction(transactionId++, giro,
                        "Familienhotel Nordsee", "Sommerurlaub Familie Beispiel", "-428.00", vacationDate,
                        categories.get("Reisen"), labels.get("Urlaub"), labels.get("Kinder")));
            }

            LocalDate transferDate = month.withDayOfMonth(Math.min(27, dayLimit));
            root.getTransactions().add(historicalTransaction(transactionId++, giro,
                    "Dauerauftrag Sparkonto", "Sparrate Familie Beispiel", "-250.00", transferDate,
                    categories.get("Sparen"), labels.get("Wiederkehrend"), labels.get("Familie")));
            root.getTransactions().add(historicalTransaction(transactionId++, savings,
                    "Familien-Girokonto", "Sparrate Familie Beispiel", "250.00", transferDate,
                    categories.get("Sparen"), labels.get("Wiederkehrend"), labels.get("Familie")));
            if (month.getMonthValue() % 3 == 0) {
                LocalDate interestDate = month.withDayOfMonth(Math.min(30, dayLimit));
                root.getTransactions().add(historicalTransaction(transactionId++, savings,
                        "Beispielbank", "Sparzinsen Familie Beispiel", "4.82", interestDate,
                        categories.get("Sonstige Einnahmen"), labels.get("Familie"), null));
            }
            month = month.plusMonths(1);
        }
    }

    private Transaction historicalTransaction(long id, BankAccount account, String payee, String purpose,
                                              String amount, LocalDate date, Category category,
                                              Label firstLabel, Label secondLabel) {
        HashSet<Long> labelIds = new HashSet<>();
        if (firstLabel != null) {
            labelIds.add(firstLabel.getId());
        }
        if (secondLabel != null) {
            labelIds.add(secondLabel.getId());
        }
        LocalDateTime timestamp = date.atTime(LocalTime.NOON);
        return Transaction.builder()
                .id(id)
                .accountId(account.getId())
                .originalPayee(payee)
                .payeeDisplay(payee)
                .purpose(purpose)
                .amount(new BigDecimal(amount))
                .bookingDate(date)
                .valueDate(date)
                .transactionType(new BigDecimal(amount).signum() < 0 ? "DEBIT" : "CREDIT")
                .checksum("demo-seed-" + id)
                .categoryId(category.getId())
                .labelIds(labelIds)
                .booked(true)
                .createdAt(timestamp)
                .updatedAt(timestamp)
                .build();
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

    private record HistoricalPattern(String payee, String purpose, String amount, String category, String label) {
    }

    private record FeedPattern(String payee, String purpose, String amount) {
    }
}
