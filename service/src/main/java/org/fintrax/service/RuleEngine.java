package org.fintrax.service;

import lombok.extern.slf4j.Slf4j;
import org.fintrax.model.*;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

@Slf4j
@Service
public class RuleEngine {
    private final PersistenceService persistence;
    private final ActivityLogger activityLogger;

    public RuleEngine(PersistenceService persistence, ActivityLogger activityLogger) {
        this.persistence = persistence;
        this.activityLogger = activityLogger;
    }

    public List<Transaction> applyRules(Transaction transaction) {
        TransactionRulePreview preview = previewTransaction(transaction, enabledRules(), null, false);
        if (!preview.matchedRuleNames().isEmpty()) {
            applyPreview(transaction, preview);
            persistence.save(transaction);
            log.debug("Rules matched transaction {}: {}", transaction.getId(), preview.matchedRuleNames());
        }
        return List.of(transaction);
    }

    public RuleApplicationPreview previewRules(boolean onlyFillMissing) {
        List<Rule> enabledRules = enabledRules();
        List<TransactionRulePreview> matchingTransactions = persistence.root().getTransactions().stream()
                .map(transaction -> previewTransaction(transaction, enabledRules, null, onlyFillMissing))
                .filter(preview -> !preview.matchedRuleNames().isEmpty())
                .toList();
        return new RuleApplicationPreview(matchingTransactions);
    }

    public RuleApplicationPreview previewRulesForTransactions(List<Long> transactionIds, boolean onlyFillMissing) {
        Set<Long> requestedIds = Set.copyOf(transactionIds);
        List<Rule> enabledRules = enabledRules();
        List<TransactionRulePreview> matchingTransactions = persistence.root().getTransactions().stream()
                .filter(transaction -> requestedIds.contains(transaction.getId()))
                .map(transaction -> previewTransaction(transaction, enabledRules, null, onlyFillMissing))
                .filter(preview -> !preview.matchedRuleNames().isEmpty())
                .toList();
        return new RuleApplicationPreview(matchingTransactions);
    }

    public RuleApplicationPreview previewSingleRule(Long ruleId, boolean onlyFillMissing) {
        Rule selectedRule = persistence.findRule(ruleId);
        if (selectedRule == null) {
            throw new IllegalArgumentException("Rule not found: " + ruleId);
        }
        if (!selectedRule.isEnabled()) {
            throw new IllegalArgumentException("Cannot apply disabled rule: " + ruleId);
        }

        List<Rule> enabledRules = enabledRules();
        List<TransactionRulePreview> matchingTransactions = persistence.root().getTransactions().stream()
                .filter(transaction -> matchesRule(transaction, selectedRule))
                .map(transaction -> previewTransaction(transaction, enabledRules, selectedRule, onlyFillMissing))
                .toList();
        return new RuleApplicationPreview(matchingTransactions);
    }

    public void applyReviewedRules(RuleApplicationPreview preview) {
        for (TransactionRulePreview reviewed : preview.transactionsWithChanges()) {
            Transaction transaction = persistence.findTransaction(reviewed.transactionId());
            if (transaction == null) {
                continue;
            }
            applyPreview(transaction, reviewed);
            transaction.setUpdatedAt(LocalDateTime.now());
            persistence.save(transaction);
        }
        log.info("Applied reviewed rules to {} transactions", preview.transactionsWithChanges().size());
    }

    private List<Rule> enabledRules() {
        return persistence.root().getRules().stream()
                .filter(Rule::isEnabled)
                .sorted((first, second) -> Integer.compare(first.getPriority(), second.getPriority()))
                .toList();
    }

    private boolean matchesRule(Transaction transaction, Rule rule) {
        if (rule.getMatchMode() == RuleMatchMode.ANY) {
            return rule.getConditions().stream().anyMatch(condition -> matchesCondition(transaction, condition));
        }
        return rule.getConditions().stream().allMatch(condition -> matchesCondition(transaction, condition));
    }

    private boolean matchesCondition(Transaction transaction, RuleCondition condition) {
        List<String> values = getFieldValues(transaction, condition.getMatchField()).stream()
                .filter(Objects::nonNull)
                .toList();
        if (values.isEmpty() && condition.getOperator() != Operator.AMOUNT_RANGE) return false;

        return switch (condition.getOperator()) {
            case CONTAINS -> condition.getValue() != null && values.stream()
                    .anyMatch(value -> containsIgnoreCase(value, condition.getValue()));
            case CONTAINS_NOT -> condition.getValue() != null && values.stream()
                    .noneMatch(value -> containsIgnoreCase(value, condition.getValue()));
            case REGEX -> values.stream().anyMatch(value -> regexMatches(value, condition.getValue(), false));
            case NOT_REGEX -> values.stream().allMatch(value -> regexMatches(value, condition.getValue(), true));
            case EQUALS -> condition.getValue() != null && values.stream()
                    .anyMatch(value -> value.equalsIgnoreCase(condition.getValue()));
            case NOT_EQUALS -> condition.getValue() != null && values.stream()
                    .noneMatch(value -> value.equalsIgnoreCase(condition.getValue()));
            case AMOUNT_RANGE -> {
                BigDecimal amount = transaction.getAmount();
                BigDecimal min = condition.getAmountMin();
                BigDecimal max = condition.getAmountMax();
                yield (min == null || amount.compareTo(min) >= 0) &&
                        (max == null || amount.compareTo(max) <= 0);
            }
        };
    }

    private boolean containsIgnoreCase(String value, String searchTerm) {
        return value.toLowerCase(Locale.ROOT).contains(searchTerm.toLowerCase(Locale.ROOT));
    }

    private boolean regexMatches(String value, String regex, boolean negate) {
        if (value == null || regex == null) return false;
        try {
            boolean matches = Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE)
                    .matcher(value).matches();
            return negate != matches;
        } catch (PatternSyntaxException exception) {
            log.warn("Invalid regular expression in stored rule condition", exception);
            return false;
        }
    }

    private List<String> getFieldValues(Transaction transaction, MatchField field) {
        return switch (field) {
            case PAYEE_NAME -> Arrays.asList(transaction.getPayeeDisplay() != null
                    ? transaction.getPayeeDisplay() : transaction.getOriginalPayee());
            case PURPOSE -> Arrays.asList(transaction.displayPurpose());
            case PAYEE_OR_PURPOSE -> Arrays.asList(
                    transaction.getPayeeDisplay() != null ? transaction.getPayeeDisplay() : transaction.getOriginalPayee(),
                    transaction.displayPurpose());
            case AMOUNT -> List.of(transaction.getAmount().toString());
            case ACCOUNT -> List.of(transaction.getAccountId().toString());
            case TRANSACTION_TYPE -> Arrays.asList(transaction.getTransactionType());
        };
    }

    private TransactionRulePreview previewTransaction(Transaction transaction, List<Rule> rules,
                                                       Rule selectedRule, boolean onlyFillMissing) {
        List<Rule> matchedRules = rules.stream().filter(rule -> matchesRule(transaction, rule)).toList();
        Set<Long> currentLabels = transaction.getLabelIds() == null
                ? Set.of() : new HashSet<>(transaction.getLabelIds());
        if (matchedRules.isEmpty()) {
            return new TransactionRulePreview(transaction.getId(), transaction.getBookingDate(),
                    transaction.getValueDate(), payee(transaction), transaction.displayPurpose(),
                    transaction.getAmount(), transaction.getAccountId(), transaction.getCategoryId(),
                    transaction.getCategoryId(), currentLabels, currentLabels,
                    transaction.getNote(), transaction.getNote(), List.of());
        }

        List<Rule> actionRules = selectedRule == null ? matchedRules : List.of(selectedRule);
        Rule selectedActionRule = actionRules.get(0);
        RuleAction categoryAction = selectedActionRule.getActions().stream()
                .filter(action -> action.getActionType() == ActionType.ASSIGN_CATEGORY)
                .findFirst().orElse(null);
        Long assignedCategoryId = categoryAction == null
                ? transaction.getCategoryId() : categoryAction.getCategoryId();
        if (onlyFillMissing && transaction.getCategoryId() != null) {
            assignedCategoryId = transaction.getCategoryId();
        }

        String proposedNote = transaction.getNote();

        Set<Long> proposedLabels = new HashSet<>(currentLabels);
        actionRules.stream().flatMap(rule -> rule.getActions().stream())
                .filter(action -> action.getActionType() == ActionType.ADD_LABEL)
                .map(RuleAction::getLabelId)
                .filter(Objects::nonNull)
                .forEach(proposedLabels::add);

        return new TransactionRulePreview(transaction.getId(), transaction.getBookingDate(),
                transaction.getValueDate(), payee(transaction), transaction.displayPurpose(),
                transaction.getAmount(), transaction.getAccountId(), transaction.getCategoryId(),
                assignedCategoryId, currentLabels, proposedLabels, transaction.getNote(), proposedNote,
                matchedRules.stream().map(Rule::getName).toList());
    }

    private String payee(Transaction transaction) {
        return transaction.getPayeeDisplay() != null
                ? transaction.getPayeeDisplay() : transaction.getOriginalPayee();
    }

    private void applyPreview(Transaction transaction, TransactionRulePreview preview) {
        transaction.setCategoryId(preview.proposedCategoryId());
        transaction.setLabelIds(new HashSet<>(preview.proposedLabelIds()));
        transaction.setNote(preview.proposedNote());
    }

    public List<Transaction> previewRule(Rule rule) {
        return persistence.root().getTransactions().stream()
                .filter(transaction -> matchesRule(transaction, rule))
                .toList();
    }

    public int countMatchingTransactions(Rule rule) {
        return (int) persistence.root().getTransactions().stream()
                .filter(transaction -> matchesRule(transaction, rule))
                .count();
    }

    public RuleMatchSummary getMatchSummary(Rule rule) {
        List<Rule> otherRules = persistence.root().getRules().stream()
                .filter(candidate -> !Objects.equals(candidate.getId(), rule.getId()))
                .sorted((first, second) -> Integer.compare(first.getPriority(), second.getPriority()))
                .toList();
        int matchingTransactions = 0;
        int conflictingTransactions = 0;
        Set<Long> conflictingRuleIds = new HashSet<>();
        for (Transaction transaction : persistence.root().getTransactions()) {
            if (!matchesRule(transaction, rule)) continue;
            matchingTransactions++;
            List<Rule> matchedOtherRules = otherRules.stream()
                    .filter(otherRule -> matchesRule(transaction, otherRule))
                    .toList();
            if (!matchedOtherRules.isEmpty()) {
                conflictingTransactions++;
                matchedOtherRules.stream().map(Rule::getId).forEach(conflictingRuleIds::add);
            }
        }
        List<RuleMatchSummary.MatchingRule> conflicts = otherRules.stream()
                .filter(otherRule -> conflictingRuleIds.contains(otherRule.getId()))
                .map(otherRule -> new RuleMatchSummary.MatchingRule(
                        otherRule.getName(), otherRule.getPriority()))
                .toList();
        return new RuleMatchSummary(matchingTransactions, conflictingTransactions, conflicts);
    }

    public Map<Long, List<RuleMatchSummary.MatchingRule>> getMatchingRulesForTransactions(List<Long> transactionIds) {
        Set<Long> requestedIds = Set.copyOf(transactionIds);
        List<Rule> rules = persistence.root().getRules().stream()
                .sorted((first, second) -> Integer.compare(first.getPriority(), second.getPriority()))
                .toList();
        Map<Long, List<RuleMatchSummary.MatchingRule>> matchingRulesByTransaction = new HashMap<>();
        for (Transaction transaction : persistence.root().getTransactions()) {
            if (requestedIds.contains(transaction.getId())) {
                List<RuleMatchSummary.MatchingRule> matchingRules = rules.stream()
                        .filter(candidate -> matchesRule(transaction, candidate))
                        .map(candidate -> new RuleMatchSummary.MatchingRule(
                                candidate.getName(), candidate.getPriority()))
                        .toList();
                matchingRulesByTransaction.put(transaction.getId(), matchingRules);
            }
        }
        return Map.copyOf(matchingRulesByTransaction);
    }

}
