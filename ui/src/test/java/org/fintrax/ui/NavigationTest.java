package org.fintrax.ui;

import javafx.scene.control.Button;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import org.fintrax.config.I18n;
import org.fintrax.model.ActionType;
import org.fintrax.model.Category;
import org.fintrax.model.MatchField;
import org.fintrax.model.Operator;
import org.fintrax.model.Rule;
import org.fintrax.model.RuleAction;
import org.fintrax.model.RuleCondition;
import org.fintrax.model.Transaction;
import org.fintrax.service.CategoryService;
import org.fintrax.service.RuleService;
import org.fintrax.service.TransactionService;
import org.fintrax.uitest.pom.ApplicationPOM;
import org.fintrax.uitest.pom.ClassificationsViewPOM;
import org.fintrax.uitest.pom.FilterPanelPOM;
import org.fintrax.uitest.pom.RulesViewPOM;
import org.fintrax.uitest.pom.SettingsViewPOM;
import org.fintrax.uitest.pom.TransactionTablePOM;
import org.fintrax.uitest.pom.TransactionViewPOM;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NavigationTest extends AbstractUITest {
    private ApplicationPOM application;

    @Override
    public void start(Stage stage) throws Exception {
        application = showView(stage, "main", (root, reloader) -> new ApplicationPOM(root, this, reloader));
    }

    @Test
    void navigationLoadsTheSelectedViewController() {
        assertTrue(application.isControllerLoaded("org.fintrax.ui.controller.BankAccountsController"));

        Map<String, String> navigationTargets = Map.of(
                "bankAccountsButton", "org.fintrax.ui.controller.BankAccountsController",
                "transactionsButton", "org.fintrax.ui.controller.TransactionsController",
                "classificationsButton", "org.fintrax.ui.controller.ClassificationsController",
                "rulesButton", "org.fintrax.ui.controller.RulesController",
                "activityLogButton", "org.fintrax.ui.controller.ActivityLogController",
                "settingsButton", "org.fintrax.ui.controller.SettingsController");
        var menu = application.menu();
        for (Map.Entry<String, String> target : navigationTargets.entrySet()) {
            menu.clickMenuItem(target.getKey());
            assertTrue(application.isControllerLoaded(target.getValue()));
            assertTrue(menu.isActive(target.getKey()));
        }
    }

    @Test
    void transactionViewsUseViewSpecificDefaultRangesWhenNoneAreSaved() {
        LocalDate today = LocalDate.now();
        TransactionViewPOM transactions = application.menu().clickMenuItemTransactions();
        assertDateFilter(transactions.search(), "THIS_YEAR", LocalDate.of(today.getYear(), 1, 1),
                    LocalDate.of(today.getYear(), 12, 31));
        ClassificationsViewPOM classifications = application.menu().openClassifications();
        assertDateFilter(classifications.filters(), "THIS_YEAR", LocalDate.of(today.getYear(), 1, 1),
                LocalDate.of(today.getYear(), 12, 31));
        RulesViewPOM rules = application.menu().openRules();
        assertDateFilter(rules.filters(), "ALL_TIME", null, null);
    }

    @Test
    void filtersAndViewSelectionsSurviveNavigationForTheCurrentSession() throws Exception {
        String suffix = Long.toString(System.nanoTime());
        LocalDate today = LocalDate.now();
        Category category = applicationContext.getBean(CategoryService.class)
                .createCategory("Session category " + suffix, null, null);
        String ruleName = "Session rule " + suffix;
        Rule rule = applicationContext.getBean(RuleService.class).createRule(ruleName,
                List.of(RuleCondition.builder().matchField(MatchField.PAYEE_NAME)
                        .operator(Operator.CONTAINS).value(suffix).build()),
                List.of(RuleAction.builder().actionType(ActionType.ASSIGN_CATEGORY)
                        .categoryId(category.getId()).build()));

        TransactionViewPOM transactionView = application.menu().clickMenuItemTransactions();
        transactionView.search().search().setText("transaction filter " + suffix);
        transactionView.search().setMinAmount(new BigDecimal("12.50"))
                .setMaxAmount(new BigDecimal("250.00"))
                .setDatePreset("CUSTOM")
                .setDateRange(LocalDate.of(2025, 2, 1), LocalDate.of(2025, 2, 28))
                .expand()
                .selectCategory(category.getName());

        ClassificationsViewPOM classifications = application.menu().openClassifications();
        classifications.filters().search().setText("classification filter " + suffix);
        classifications.categoryTree().selectCategory(category.getName());
        classifications.filters().setDatePreset("PREVIOUS_YEAR");

        RulesViewPOM rules = application.menu().openRules();
        rules.filters().search().setText("rules transaction filter " + suffix);
        rules.ruleSearch().setText(ruleName);
        rules.selectRule(rule.getId()).filters().setDatePreset("THIS_MONTH");

        transactionView = application.menu().clickMenuItemTransactions();
        FilterPanelPOM transactionFilters = transactionView.search();
        assertEquals("transaction filter " + suffix, transactionFilters.search().getText());
        assertEquals("12.50", transactionFilters.minAmountText());
        assertEquals("250.00", transactionFilters.maxAmountText());
        assertEquals(category.getName(), transactionFilters.categoryFilterText());
        assertEquals("CUSTOM", transactionFilters.datePreset());
        assertEquals(LocalDate.of(2025, 2, 1), transactionFilters.fromDate());
        assertEquals(LocalDate.of(2025, 2, 28), transactionFilters.toDate());
        assertTrue(transactionFilters.isExpanded());

        classifications = application.menu().openClassifications();
        assertEquals("classification filter " + suffix, classifications.filters().search().getText());
        assertEquals(category.getName(), classifications.categoryTree().selectedItem().getValue());
        assertDateFilter(classifications.filters(), "PREVIOUS_YEAR", LocalDate.of(today.getYear() - 1, 1, 1),
                LocalDate.of(today.getYear() - 1, 12, 31));

        rules = application.menu().openRules();
        assertEquals("rules transaction filter " + suffix, rules.filters().search().getText());
        assertEquals(ruleName, rules.ruleSearch().getText());
        assertEquals(rule.getId(), rules.selectedRuleId());
        assertDateFilter(rules.filters(), "THIS_MONTH", today.withDayOfMonth(1), today.withDayOfMonth(today.lengthOfMonth()));
    }

    private void assertDateFilter(FilterPanelPOM filters, String preset, LocalDate fromDate, LocalDate toDate) {
        assertEquals(preset, filters.datePreset());
        assertEquals(fromDate, filters.fromDate());
        assertEquals(toDate, filters.toDate());
    }

    @Test
    void sidebarToggleShowsIconsWithoutLabelsAndRestoresThem() {
        var menu = application.menu();
        double initialWidth = menu.getWidth();
        assertEquals(200.0, initialWidth);

        menu.toggleSidebar();
        assertEquals(60.0, menu.getWidth());
        assertTrue(menu.isCollapsed());

        Map<String, String> navigationLabels = Map.of(
                "bankAccountsButton", "view.bankAccounts",
                "transactionsButton", "view.transactions",
                "classificationsButton", "view.classifications",
                "rulesButton", "view.rules",
                "activityLogButton", "view.activityLog",
                "settingsButton", "view.settings");
        for (Map.Entry<String, String> entry : navigationLabels.entrySet()) {
            assertEquals("", menu.buttonText(entry.getKey()));
            assertEquals(I18n.get(entry.getValue()), menu.accessibleText(entry.getKey()));
            assertEquals(I18n.get(entry.getValue()), menu.tooltipText(entry.getKey()));
            assertTrue(menu.hasIconGraphic(entry.getKey()));
        }

        menu.toggleSidebar();
        assertEquals(200.0, menu.getWidth());
        assertFalse(menu.isCollapsed());
        for (Map.Entry<String, String> entry : navigationLabels.entrySet()) {
            assertEquals(I18n.get(entry.getValue()), menu.buttonText(entry.getKey()));
            assertNull(menu.tooltipText(entry.getKey()));
        }
    }

    @Test
    void themeSwitchingUpdatesSceneThemeClass() {
        application.settings().selectThemeLight();
        assertFalse(application.isDarkTheme());

        application.settings().selectThemeDark();
        assertTrue(application.isDarkTheme());
    }

    @Test
    void themeSwitchingWorksWhenEventThreadHasNoContextClassLoader() {
        var settings = application.settings();

        application.onFxThread(() -> {
            Thread eventThread = Thread.currentThread();
            ClassLoader originalClassLoader = eventThread.getContextClassLoader();
            eventThread.setContextClassLoader(null);
            try {
                assertDoesNotThrow(settings::selectThemeDark);
                assertNull(eventThread.getContextClassLoader(), "theme switch should restore the event thread loader");
                assertTrue(application.isDarkTheme());
            } finally {
                eventThread.setContextClassLoader(originalClassLoader);
            }
        });
    }

    @Test
    void newDialogsInheritCurrentThemeAndFintraxStyles() {
        application.settings().selectThemeDark();
        DialogPane[] pane = new DialogPane[1];
        application.onFxThread(() -> {
            Dialog<Button> dialog = new Dialog<>();
            FintraxUI.configureDialog(dialog);
            pane[0] = dialog.getDialogPane();
        });

        assertTrue(pane[0].getStyleClass().contains("theme-dark"));
        assertTrue(pane[0].getStylesheets().stream().anyMatch(path -> path.endsWith("fintrax.css")));
    }

    @Test
    void navigationButtonsKeepLocalizedLabelsAlongsideFeatherIcons() {
        Map<String, String> navigationLabels = Map.of(
                "bankAccountsButton", "view.bankAccounts",
                "transactionsButton", "view.transactions",
                "classificationsButton", "view.classifications",
                "rulesButton", "view.rules",
                "activityLogButton", "view.activityLog",
                "settingsButton", "view.settings");

        var menu = application.menu();
        for (Map.Entry<String, String> entry : navigationLabels.entrySet()) {
            assertEquals(I18n.get(entry.getValue()), menu.buttonText(entry.getKey()));
            assertTrue(menu.hasIconGraphic(entry.getKey()));
        }
    }

    @Test
    void selectedTransactionsUseDarkAccentAndKeepColumnBordersInBothThemes() {
        TransactionService transactionService = applicationContext.getBean(TransactionService.class);
        application.onFxThread(() -> {
            transactionService.createTransaction(Transaction.builder()
                    .originalPayee("Border sample one")
                    .bookingDate(LocalDate.of(2026, 10, 21))
                    .amount(new BigDecimal("-10.00"))
                    .build());
            transactionService.createTransaction(Transaction.builder()
                    .originalPayee("Border sample two")
                    .bookingDate(LocalDate.of(2026, 10, 20))
                    .amount(new BigDecimal("20.00"))
                    .build());
        });
        Color[] borderColors = new Color[4];
        Color[] stripedSelectionColors = new Color[2];

        for (int themeIndex = 0; themeIndex < 2; themeIndex++) {
            String theme = themeIndex == 0 ? "light" : "dark";
            int colorIndex = themeIndex * 2;
            SettingsViewPOM settings = application.settings();
            if (themeIndex == 0) {
                settings.selectThemeLight();
            } else {
                settings.selectThemeDark();
            }
            TransactionViewPOM transactions = application.menu().clickMenuItemTransactions();
            TransactionTablePOM table = transactions.table();
            table.clearSelection().selectRow(1).layout();
            stripedSelectionColors[colorIndex / 2] = table.rowBackgroundColor(1);
            assertEquals(Color.WHITE, table.cellTextColor(1, "amount-positive"),
                    "positive amount text should be white in selected rows");
            table.clearSelection().selectRow(0).layout();
            assertEquals(Color.WHITE, table.cellTextColor(0, "amount-negative"),
                    "negative amount text should be white in selected rows");
            borderColors[colorIndex] = table.rightBorderColor(0);
            borderColors[colorIndex + 1] = table.rightBorderColor(1);
            Color expectedSelectionColor = themeIndex == 0 ? Color.web("#0969da") : Color.web("#1f6feb");
            assertEquals(expectedSelectionColor, stripedSelectionColors[themeIndex],
                    "striped selected row should use a dark accent fill in " + theme + " theme");
            assertEquals(borderColors[themeIndex * 2 + 1], borderColors[themeIndex * 2],
                    "selected row border should match unselected row in " + theme + " theme");
        }
    }

    @Test
    void changingThemeFromSettingsUpdatesTheOpenWindowImmediately() {
        application.settings().selectThemeLight();
        var previousBackground = application.contentBackground();
        assertNotNull(previousBackground);

        for (String theme : new String[]{"Dark", "Light", "Dark"}) {
            application.settings().selectTheme(theme);
            var currentBackground = application.contentBackground();
            assertNotEquals(previousBackground, currentBackground,
                    "content surface should update immediately after switching to " + theme);
            boolean darkTheme = "Dark".equals(theme);
            assertEquals(darkTheme, application.isDarkTheme());
            previousBackground = currentBackground;
        }
    }

}
