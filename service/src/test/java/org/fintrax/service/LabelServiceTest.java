package org.fintrax.service;

import org.fintrax.model.*;

import org.junit.jupiter.api.BeforeEach;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LabelServiceTest {
    private InMemoryPersistence persistence;
    private ActivityLogger activityLogger;

    private LabelService labelService;

    @BeforeEach
    void setUp() {
        persistence = new InMemoryPersistence();
        activityLogger = new ActivityLogger(persistence);

        labelService = new LabelService(persistence, activityLogger);
    }

    @Test
    void testCreateLabel() {
        Label label = labelService.createLabel("Important", "#FF0000", "High priority");

        assertNotNull(label.getId());

        assertEquals("Important", label.getName());

        assertEquals("#FF0000", label.getColor());
    }

    @Test
    void createLabelAllocatesIdAboveDataAddedAfterServiceInitialization() {
        persistence.root().getLabels().add(Label.builder().id(10L).name("Existing").build());

        Label created = labelService.createLabel("New", null, null);

        assertEquals(11L, created.getId());
    }

    @Test
    void testDuplicateNameRejected() {
        labelService.createLabel("Important", "#FF0000", null);

        assertThrows(IllegalArgumentException.class, () ->
                labelService.createLabel("important", "#00FF00", null));
    }

    @Test
    void testDeleteLabelRemovesFromTransactions() {
        Label label = labelService.createLabel("Tag", "#0000FF", null);

        Transaction tx = Transaction.builder()
                .id(1L).accountId(1L).originalPayee("Test")
                .amount(java.math.BigDecimal.ONE)
                .bookingDate(java.time.LocalDate.now())
                .valueDate(java.time.LocalDate.now())
                .checksum("c1")
                .build();

        tx.getLabelIds().add(label.getId());

        persistence.root().getTransactions().add(tx);

        labelService.deleteLabel(label.getId());

        assertTrue(persistence.root().getTransactions().get(0).getLabelIds().isEmpty());
    }
}
