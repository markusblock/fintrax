package org.fintrax.fintx;

import org.fintrax.model.Transaction;
import org.junit.jupiter.api.Test;
import org.kapott.hbci.GV_Result.GVRKUms.UmsLine;
import org.kapott.hbci.exceptions.HBCI_Exception;
import org.kapott.hbci.exceptions.ProcessException;
import org.kapott.hbci.status.HBCIDialogStatus;
import org.kapott.hbci.status.HBCIExecStatus;
import org.kapott.hbci.status.HBCIMsgStatus;
import org.kapott.hbci.status.HBCIRetVal;
import org.kapott.hbci.structures.Konto;
import org.kapott.hbci.structures.Value;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FinTsAdapterTest {
    @Test
    void detectsInvalidPinResponsesAcrossDialogMessages() {
        HBCIMsgStatus invalidPin = new HBCIMsgStatus();
        invalidPin.globStatus.addRetVal(new HBCIRetVal(null, null, null,
                "9942", "Invalid PIN", null));
        HBCIDialogStatus dialog = new HBCIDialogStatus();
        dialog.msgStatus = new HBCIMsgStatus[]{new HBCIMsgStatus(), invalidPin};
        HBCIExecStatus status = new HBCIExecStatus();
        status.addDialogStatus("bank", dialog);

        assertTrue(FinTsAdapter.hasInvalidPinResponse(status));

        HBCIExecStatus successfulStatus = new HBCIExecStatus();
        HBCIDialogStatus successfulDialog = new HBCIDialogStatus();
        successfulDialog.msgStatus = new HBCIMsgStatus[]{new HBCIMsgStatus()};
        successfulStatus.addDialogStatus("bank", successfulDialog);
        assertFalse(FinTsAdapter.hasInvalidPinResponse(successfulStatus));
    }

    @Test
    void detectsInvalidPinResponseWrappedByHandlerInitialization() {
        HBCIMsgStatus invalidPin = new HBCIMsgStatus();
        invalidPin.globStatus.addRetVal(new HBCIRetVal(null, null, null,
                "9942", "Invalid PIN", null));
        ProcessException rejectedSync = new ProcessException("System ID sync failed", invalidPin);
        HBCI_Exception handlerInitializationFailure = new HBCI_Exception(rejectedSync);

        assertTrue(FinTsAdapter.hasInvalidPinResponse(handlerInitializationFailure));

        HBCIMsgStatus otherFailure = new HBCIMsgStatus();
        otherFailure.globStatus.addRetVal(new HBCIRetVal(null, null, null,
                "9999", "Other failure", null));
        assertFalse(FinTsAdapter.hasInvalidPinResponse(
                new HBCI_Exception(new ProcessException("Sync failed", otherFailure))));
    }

    @Test
    void mapsAdditionalTransactionReferencesFromFinTs() throws BankingException {
        UmsLine line = new UmsLine();
        line.value = new Value(BigDecimal.ONE);
        line.endToEndId = "E2E-123";
        line.mandateId = "MANDATE-123";
        line.customerref = "CUSTOMER-123";
        line.primanota = "PRIMANOTA-123";
        line.gvcode = "166";
        line.other = new Konto();
        line.other.creditorid = "CREDITOR-123";

        Transaction transaction = new FinTsAdapter().mapUmsLine(line, 42L, true);

        assertEquals("E2E-123", transaction.getEndToEndId());
        assertEquals("MANDATE-123", transaction.getMandateId());
        assertEquals("CREDITOR-123", transaction.getCreditorId());
        assertEquals("CUSTOMER-123", transaction.getCustomerReference());
        assertEquals("PRIMANOTA-123", transaction.getPrimanota());
        assertEquals("166", transaction.getGvCode());
    }

    // ---- Purpose marker extraction (parser-level) ----

    @Test
    void normalizesMultiSpaceWhitespaceAroundMarkers() {
        String normalized = FinTPurposeMarkerParser.normalizePurpose(
                "EREF+abc++MREF+xyz");
        assertEquals("EREF+abc++MREF+xyz", normalized);

        String multi = FinTPurposeMarkerParser.normalizePurpose(
                "  EREF+abc    MREF+xyz  ");
        assertEquals("EREF+abc MREF+xyz", multi);
    }

    @Test
    void extractsSingleMarker() {
        Map<String, String> markers = FinTPurposeMarkerParser.parseMarkers("EREF+e2e-value");
        assertEquals("e2e-value", markers.get("EREF"));
        assertTrue(markers.isEmpty() || !markers.containsKey("MREF"));
    }

    @Test
    void extractsAllThreeRecognizedMarkers() {
        Map<String, String> markers = FinTPurposeMarkerParser.parseMarkers(
                "EREF+endToEnd MREF+mandate CRED+creditor");
        assertEquals("endToEnd", markers.get("EREF"));
        assertEquals("mandate", markers.get("MREF"));
        assertEquals("creditor", markers.get("CRED"));
        assertEquals(3, markers.size());
    }

    @Test
    void extractsMarkersWithMultipleSpacesBetweenThem() {
        Map<String, String> markers = FinTPurposeMarkerParser.parseMarkers(
                "EREF+endToEnd    MREF+mandate    CRED+creditor");
        assertEquals("endToEnd", markers.get("EREF"));
        assertEquals("mandate", markers.get("MREF"));
        assertEquals("creditor", markers.get("CRED"));
    }

    @Test
    void extractsMarkersInAnyOrderAcrossTabsAndLineBreaks() {
        Map<String, String> markers = FinTPurposeMarkerParser.parseMarkers(
                "CRED+creditor\tEREF+end-to-end\nMREF+mandate");

        assertEquals("creditor", markers.get("CRED"));
        assertEquals("end-to-end", markers.get("EREF"));
        assertEquals("mandate", markers.get("MREF"));
    }

    @Test
    void returnsEmptyMapForNullAndBlankInput() {
        assertTrue(FinTPurposeMarkerParser.parseMarkers(null).isEmpty());
        assertTrue(FinTPurposeMarkerParser.parseMarkers("").isEmpty());
        assertTrue(FinTPurposeMarkerParser.parseMarkers("   ").isEmpty());
    }

    @Test
    void preservesUnknownMarkersInStrippedText() {
        // ISTD and SVWZ are not recognized → preserved in output
        String stripped = FinTPurposeMarkerParser.stripRecognizedMarkers(
                "CRED+cid ISTD+some-text SVWZ+narration");
        assertEquals("ISTD+some-text SVWZ+narration", stripped);
    }

    @Test
    void stripsOnlyRecognizedMarkersLeavingOtherContent() {
        String stripped = FinTPurposeMarkerParser.stripRecognizedMarkers(
                "Some text before CRED+cid and some after");
        assertEquals("Some text before and some after", stripped);
    }

    // ---- Integration: marker parsing in mapUmsLine ----

    @Test
    void fillsEndToEndIdFromMarkerWhenDirectFieldIsAbsent() throws BankingException {
        UmsLine line = new UmsLine();
        line.value = new Value(BigDecimal.ONE);
        line.usage = List.of("EREF+e2e-from-purpose");

        Transaction tx = new FinTsAdapter().mapUmsLine(line, 1L, true);

        assertEquals("e2e-from-purpose", tx.getEndToEndId());
    }

    @Test
    void fillsMandateIdFromMarkerWhenDirectFieldIsAbsent() throws BankingException {
        UmsLine line = new UmsLine();
        line.value = new Value(BigDecimal.ONE);
        line.usage = List.of("MREF+mandate-ref");

        Transaction tx = new FinTsAdapter().mapUmsLine(line, 1L, true);

        assertEquals("mandate-ref", tx.getMandateId());
    }

    @Test
    void fillsCreditorIdFromMarkerWhenDirectFieldIsAbsent() throws BankingException {
        UmsLine line = new UmsLine();
        line.value = new Value(BigDecimal.ONE);
        line.usage = List.of("CRED+DE98ZZZ09999999999");

        Transaction tx = new FinTsAdapter().mapUmsLine(line, 1L, true);

        assertEquals("DE98ZZZ09999999999", tx.getCreditorId());
    }

    @Test
    void directFinTsFieldsTakePrecedenceOverMarkers() throws BankingException {
        UmsLine line = new UmsLine();
        line.value = new Value(BigDecimal.ONE);
        line.endToEndId = "E2E-DIRECT";
        line.usage = List.of("EREF+e2e-from-purpose");

        Transaction tx = new FinTsAdapter().mapUmsLine(line, 1L, true);

        assertEquals("E2E-DIRECT", tx.getEndToEndId());
    }

    @Test
    void fillsAllMarkersWhenNoTypedFieldsPresent() throws BankingException {
        UmsLine line = new UmsLine();
        line.value = new Value(BigDecimal.ONE);
        line.usage = List.of("EREF+e2e MREF+mandate CRED+creditor-id");

        Transaction tx = new FinTsAdapter().mapUmsLine(line, 1L, true);

        assertEquals("e2e", tx.getEndToEndId());
        assertEquals("mandate", tx.getMandateId());
        assertEquals("creditor-id", tx.getCreditorId());
    }

    @Test
    void extractsFinTsMarkersWhenTheyArriveInDifferentOrderWithLineBreaks() throws BankingException {
        UmsLine line = new UmsLine();
        line.value = new Value(BigDecimal.ONE);
        line.usage = List.of("CRED+creditor\tMREF+mandate", "EREF+end-to-end");

        Transaction tx = new FinTsAdapter().mapUmsLine(line, 1L, true);

        assertEquals("creditor", tx.getCreditorId());
        assertEquals("mandate", tx.getMandateId());
        assertEquals("end-to-end", tx.getEndToEndId());
    }

    @Test
    void mixedDirectAndMarkerFieldsUseEachSourceIndependently() throws BankingException {
        UmsLine line = new UmsLine();
        line.value = new Value(BigDecimal.ONE);
        line.endToEndId = "E2E-DIRECT";
        line.usage = List.of("EREF+from-purpose MREF+mandate CRED+creditor");

        Transaction tx = new FinTsAdapter().mapUmsLine(line, 1L, true);

        assertEquals("E2E-DIRECT", tx.getEndToEndId());
        assertEquals("mandate", tx.getMandateId());
        assertEquals("creditor", tx.getCreditorId());
    }

    @Test
    void preservesPurposeTextAfterExtractingMarkers() throws BankingException {
        UmsLine line = new UmsLine();
        line.value = new Value(BigDecimal.ONE);
        line.usage = List.of("MREF+mandate-ref SVWZ+zahlung    an cafe\non line");

        Transaction tx = new FinTsAdapter().mapUmsLine(line, 1L, true);

        assertEquals("MREF+mandate-ref SVWZ+zahlung    an cafe\non line", tx.getPurpose());
        assertEquals("zahlung an cafe on line", tx.displayPurpose());
        assertEquals("mandate-ref", tx.getMandateId());
    }

    @Test
    void handlesMultipleOccurrencesOfSameMarkerLastValueWins() throws BankingException {
        UmsLine line = new UmsLine();
        line.value = new Value(BigDecimal.ONE);
        line.usage = List.of("EREF+first EREF+second");

        Transaction tx = new FinTsAdapter().mapUmsLine(line, 1L, true);

        assertEquals("second", tx.getEndToEndId());
    }

    @Test
    void handlesEmptyPurposeLeavesMarkerFieldsBlank() throws BankingException {
        UmsLine line = new UmsLine();
        line.value = new Value(BigDecimal.ONE);

        Transaction tx = new FinTsAdapter().mapUmsLine(line, 1L, true);

        assertEquals("", tx.getPurpose());
        assertNull(tx.getEndToEndId());
        assertNull(tx.getMandateId());
        assertNull(tx.getCreditorId());
    }
}
