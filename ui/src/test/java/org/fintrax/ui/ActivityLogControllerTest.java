package org.fintrax.ui;

import javafx.scene.control.TableColumn;
import javafx.stage.Stage;
import org.fintrax.config.I18n;
import org.fintrax.model.ActivityAction;
import org.fintrax.model.ActivityLog;
import org.fintrax.model.EntityType;
import org.fintrax.service.PersistenceService;
import org.fintrax.service.SettingsService;
import org.fintrax.uitest.pom.ActivityLogTablePOM;
import org.fintrax.uitest.pom.ActivityLogViewPOM;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActivityLogControllerTest extends AbstractUITest {
    private ActivityLogViewPOM view;

    @Override
    public void start(Stage stage) throws Exception {
        view = showView(stage, "activityLog", (root, reloader) ->
                new ActivityLogViewPOM(root, this, reloader));
    }

    @Test
    void activityLogColumnMenuPersistsVisibilityAndOrder() {
        ActivityLogTablePOM table = view.table();

        assertTrue(table.isColumnMenuOnLastColumn());
        assertEquals(List.of("col.timestamp", "col.action", "col.entityType", "col.entityId",
                        "col.description").stream().map(I18n::get).toList(),
                table.columnMenuItems().subList(0, 5));
        assertEquals(I18n.get("button.columns.reset"), table.columnMenuItems().getLast());

        List<String> originalColumnIds = table.dataColumnIds();
        try {
            table.setColumnVisible(ActivityLogTablePOM.DESCRIPTION_COLUMN_ID, false);
            assertFalse(table.isColumnVisible(ActivityLogTablePOM.DESCRIPTION_COLUMN_ID));
            assertTrue(applicationContext.getBean(SettingsService.class)
                    .getSettingValue("activity.log.columns").contains("description=false"));

            table.moveColumn(ActivityLogTablePOM.TIMESTAMP_COLUMN_ID, 1);
            assertEquals("action,timestamp,entityType,entityId,description",
                    applicationContext.getBean(SettingsService.class)
                            .getSettingValue("activity.log.columns.order"));
        } finally {
            table.setColumnVisible(ActivityLogTablePOM.DESCRIPTION_COLUMN_ID, true);
            table.restoreColumnOrder(originalColumnIds);
        }
    }

    @Test
    void activityLogFiltersEntriesByInclusiveDateRange() {
        LocalDate startDate = LocalDate.of(2098, 1, 1);
        long id = System.nanoTime();
        ActivityLog before = activityLog(id, startDate.atTime(23, 59));
        ActivityLog included = activityLog(id + 1, startDate.plusDays(1).atStartOfDay());
        ActivityLog after = activityLog(id + 2, startDate.plusDays(2).atStartOfDay());
        PersistenceService persistence = applicationContext.getBean(PersistenceService.class);
        persistence.root().getActivityLogs().addAll(List.of(before, included, after));
        persistence.save(persistence.root().getActivityLogs());

        view.setDateRange(startDate.plusDays(1), startDate.plusDays(1));

        assertEquals(List.of(included.getId()), view.table().items().stream().map(ActivityLog::getId).toList());
    }

    @Test
    void activityLogTableShowsSyncHeadlineWithoutDetailBlock() {
        long id = System.nanoTime();
        ActivityLog log = ActivityLog.builder().id(id).timestamp(LocalDateTime.now())
                .action(ActivityAction.SYNC).entityType(EntityType.ACCOUNT).entityId(1L)
                .description("Bank-Synchronisierung abgeschlossen.\n[FINTRAX_SYNC_DETAILS]\n"
                        + "Erfasste Transaktionen: 493, Neu importiert: 0, Bereits bekannt: 493\n"
                        + "Erfasster Datumsbereich: 2026-08-31 bis 2026-12-09")
                .build();
        PersistenceService persistence = applicationContext.getBean(PersistenceService.class);
        persistence.root().getActivityLogs().add(log);
        persistence.save(persistence.root().getActivityLogs());

        view.table().addItem(log);
        ActivityLog visibleLog = view.table().items().stream().filter(item -> item.getId().equals(id))
                .findFirst().orElseThrow();

        assertEquals("Bank-Synchronisierung abgeschlossen.",
                view.table().cellValue(visibleLog, ActivityLogTablePOM.DESCRIPTION_COLUMN_ID));
    }

    @Test
    void timestampSortDefaultsToNewestAndPersistsAcrossViewReload() throws Exception {
        String sortSettingKey = "activity.log.columns.sort";
        SettingsService settingsService = applicationContext.getBean(SettingsService.class);
        String previousSortOrder = settingsService.getSettingValue(sortSettingKey);
        LocalDateTime olderTimestamp = LocalDateTime.of(2025, 1, 1, 10, 0);
        LocalDateTime newerTimestamp = LocalDateTime.of(2025, 1, 2, 10, 0);
        ActivityLog olderLog = ActivityLog.builder().id(1L).timestamp(olderTimestamp).build();
        ActivityLog newerLog = ActivityLog.builder().id(2L).timestamp(newerTimestamp).build();

        try {
            settingsService.saveSettingValue(sortSettingKey, "");
            view = view.refresh();

            ActivityLogTablePOM table = view.table();
            assertEquals(List.of(I18n.get("col.timestamp")), table.sortOrderHeadings());
            assertEquals(TableColumn.SortType.DESCENDING, table.firstSortType());
            assertEquals("timestamp=DESCENDING", settingsService.getSettingValue(sortSettingKey));

            table.setItems(List.of(olderLog, newerLog)).sort();
            assertEquals(List.of(newerTimestamp, olderTimestamp),
                    table.items().stream().map(ActivityLog::getTimestamp).toList());

            table.sortBy(ActivityLogTablePOM.TIMESTAMP_COLUMN_ID, TableColumn.SortType.ASCENDING);
            assertEquals("timestamp=ASCENDING", settingsService.getSettingValue(sortSettingKey));

            view = view.refresh();

            ActivityLogTablePOM restoredTable = view.table();
            assertEquals(List.of(I18n.get("col.timestamp")), restoredTable.sortOrderHeadings());
            assertEquals(TableColumn.SortType.ASCENDING, restoredTable.firstSortType());
            restoredTable.setItems(List.of(newerLog, olderLog)).sort();
            assertEquals(List.of(olderTimestamp, newerTimestamp),
                    restoredTable.items().stream().map(ActivityLog::getTimestamp).toList());

            restoredTable.resetColumns();
            assertEquals(List.of(I18n.get("col.timestamp")), restoredTable.sortOrderHeadings());
            assertEquals(TableColumn.SortType.DESCENDING, restoredTable.firstSortType());
            assertEquals("timestamp=DESCENDING", settingsService.getSettingValue(sortSettingKey));
            assertEquals(List.of(newerTimestamp, olderTimestamp),
                    restoredTable.items().stream().map(ActivityLog::getTimestamp).toList());
        } finally {
            settingsService.saveSettingValue(sortSettingKey, previousSortOrder == null ? "" : previousSortOrder);
        }
    }

    private ActivityLog activityLog(long id, LocalDateTime timestamp) {
        return ActivityLog.builder().id(id).timestamp(timestamp).action(ActivityAction.SYNC)
                .entityType(EntityType.ACCOUNT).entityId(1L).description("Date filter test").build();
    }
}
