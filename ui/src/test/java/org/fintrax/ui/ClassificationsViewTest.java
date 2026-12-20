package org.fintrax.ui;

import javafx.scene.Parent;
import javafx.stage.Stage;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.fintrax.model.Category;
import org.fintrax.model.Transaction;
import org.fintrax.service.CategoryService;
import org.fintrax.service.TransactionService;
import org.fintrax.uitest.pom.ClassificationsViewPOM;
import org.fintrax.uitest.pom.ViewReloader;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClassificationsViewTest extends AbstractUITest {

    private Stage stage;
    private Parent initialRoot;
    private ClassificationsViewPOM view;

    @Override
    public void start(Stage stage) throws Exception {
        this.stage = stage;
        ViewLoader viewLoader = applicationContext.getBean(ViewLoader.class);
        ViewReloader reloader = () -> viewLoader.load("classifications");
        initialRoot = reloader.load();
        view = new ClassificationsViewPOM(initialRoot, reloader);
        stage.setScene(createTestScene(initialRoot));
        stage.show();
        useAllTimeDatePreset(initialRoot);
    }

    @Test
    void composesRegionsAndRefreshesFromReloader() {
        Category category = applicationContext.getBean(CategoryService.class)
                .createCategory("Refreshed screen " + System.nanoTime(), null, null);

        ClassificationsViewPOM refreshed = view.refresh();

        AtomicReference<Parent> currentRoot = new AtomicReference<>();
        interact(() -> currentRoot.set(stage.getScene().getRoot()));
        assertNotSame(initialRoot, currentRoot.get());
        assertEquals(category.getName(),
                refreshed.categoryTree().categoryItem(category.getName()).getValue());
        assertTrue(refreshed.filters().isCollapsed());
        assertEquals(0, refreshed.table().rowCount());
        assertTrue(refreshed.details().isHidden());
        assertNotSame(view, refreshed);
    }

    @Test
    void selectingCategoryShowsTransactionsFromItsSubtree() {
        Category category = categoryService().createCategory("Transactions " + System.nanoTime(), null, null);
        Category childCategory = categoryService().createCategory("Child " + System.nanoTime(), category.getId(), null);
        Category otherCategory = categoryService().createCategory("Other " + System.nanoTime(), null, null);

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

    private CategoryService categoryService() {
        return applicationContext.getBean(CategoryService.class);
    }

    private Transaction createTransaction(Long categoryId, String payee, String amount, LocalDate bookingDate) {
        return applicationContext.getBean(TransactionService.class).createTransaction(Transaction.builder()
                .categoryId(categoryId)
                .originalPayee(payee)
                .amount(new BigDecimal(amount))
                .bookingDate(bookingDate)
                .build());
    }
}
