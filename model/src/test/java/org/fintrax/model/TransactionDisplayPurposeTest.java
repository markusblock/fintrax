package org.fintrax.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TransactionDisplayPurposeTest {
    @Test
    void removesReferenceMarkersAndKeepsUnstructuredRemittanceText() {
        Transaction transaction = transaction(
                "EREF+end-to-end-1 MREF+mandate-1 CRED+creditor-1 SVWZ+invoice 42\nPayment received");

        assertEquals("invoice 42 Payment received", transaction.displayPurpose());
    }

    @Test
    void removesOnlyMarkerPrefixForUnstructuredRemittanceText() {
        Transaction transaction = transaction("SVWZ+Invoice 42 for repair parts");

        assertEquals("Invoice 42 for repair parts", transaction.displayPurpose());
    }

    @Test
    void preservesUnknownMarkersAndTheirText() {
        Transaction transaction = transaction("XREF+custom data SVWZ+invoice 42");

        assertEquals("XREF+custom data invoice 42", transaction.displayPurpose());
    }

    @Test
    void collapsesWhitespaceAndLineBreaksWithoutChangingRawPurpose() {
        String rawPurpose = "  Card   payment\n   invoice 42  ";
        Transaction transaction = transaction(rawPurpose);

        assertEquals("Card payment invoice 42", transaction.displayPurpose());
        assertEquals(rawPurpose, transaction.getPurpose());
    }

    @Test
    void returnsNullWhenRawPurposeIsNull() {
        assertNull(transaction(null).displayPurpose());
    }

    private Transaction transaction(String purpose) {
        return Transaction.builder().purpose(purpose).build();
    }
}
