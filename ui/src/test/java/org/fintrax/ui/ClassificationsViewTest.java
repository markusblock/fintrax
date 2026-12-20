package org.fintrax.ui;

import javafx.scene.Parent;
import javafx.stage.Stage;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.fintrax.model.Category;
import org.fintrax.model.EntityType;
import org.fintrax.model.Transaction;
import org.fintrax.service.CategoryService;
import org.fintrax.service.PersistenceService;
import org.fintrax.service.TransactionService;
import org.fintrax.uitest.pom.ClassificationsViewPOM;
import org.fintrax.uitest.pom.ViewReloader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClassificationsViewTest extends AbstractUITest {

    private ClassificationsViewPOM view;
    private final List<Long> categoryIds = new ArrayList<>();
    private final List<Long> transactionIds = new ArrayList<>();

    @AfterEach
    void cleanUpTestData() {
        transactionService().deleteTransactions(transactionIds);
        for (Long categoryId : categoryIds) {
            categoryService().getCategory(categoryId)
                    .ifPresent(category -> categoryService().deleteCategory(category.getId(), null, false));
        }
        persistenceService().root().getActivityLogs().removeIf(activityLog ->
                activityLog.getEntityType() == EntityType.CATEGORY
                        && categoryIds.contains(activityLog.getEntityId()));
        persistenceService().save(persistenceService().root().getActivityLogs());
        transactionIds.clear();
        categoryIds.clear();
    }

    @Override
    public void start(Stage stage) throws Exception {
        loadView(stage, "classifications");
        view = new ClassificationsViewPOM(initialRoot(), viewReloader());
        stage.setScene(createTestScene(initialRoot()));
        stage.show();
        useAllTimeDatePreset(initialRoot());
    }

    @Test
    void selectingCategoryShowsTransactionsFromItsSubtree() {
        Category category = createCategory("Transactions " + System.nanoTime(), null);
        Category childCategory = createCategory("Child " + System.nanoTime(), category.getId());
        Category otherCategory = createCategory("Other " + System.nanoTime(), null);

        createTransaction(category.getId(), "Parent transaction", "20", LocalDate.of(2025, 2, 1));
        createTransaction(childCategory.getId(), "Child transaction", "7", LocalDate.of(2025, 2, 2));
        createTransaction(otherCategory.getId(), "Unrelated", "100", LocalDate.of(2025, 3, 1));

        ClassificationsViewPOM refreshed = view.refresh();
        refreshed.categoryTree().selectCategory(category.getName());

        assertEquals(2, refreshed.table().rowCount());
        assertTrue(refreshed.table().items().stream()
                .allMatch(transaction -> Set.of(category.getId(), childCategory.getId())
                        .contains(transaction.getCategoryId())));

        refreshed.categoryTree().selectCategoriesRoot();
        assertTrue(refreshed.table().items().isEmpty());
    }

    private Category createCategory(String name, Long parentId) {
        Category category = categoryService().createCategory(name, parentId, null);
        categoryIds.add(category.getId());
        return category;
    }

    private Transaction createTransaction(Long categoryId, String payee, String amount, LocalDate bookingDate) {
        Transaction transaction = transactionService().
                createTransaction(Transaction.builder()
                        .categoryId(categoryId)
                        .originalPayee(payee)
                        .amount(new BigDecimal(amount))
                        .bookingDate(bookingDate)
                        .build());
        transactionIds.add(transaction.getId());
        return transaction;
    }
}
