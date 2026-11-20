package com.example.util

import com.example.data.model.AgreementValidityState
import com.example.data.model.RentAgreementDoc
import com.example.data.model.VacateRequestItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RentAgreementModelsTest {

    @Test
    fun `agreement validity states accurately detect valid, expiring soon, and expired`() {
        val now = 1_750_000_000_000L
        val oneDayMs = 86_400_000L

        val validDoc = RentAgreementDoc(
            renterId = 1,
            pdfBase64 = "JVBERi0=",
            endDateMs = now + 90 * oneDayMs
        )
        assertEquals(AgreementValidityState.ACTIVE, validDoc.validityState(now))
        assertEquals(90L, validDoc.daysRemaining(now))
        assertTrue(validDoc.hasDocument)

        val expiringDoc = RentAgreementDoc(
            renterId = 1,
            pdfBase64 = "JVBERi0=",
            endDateMs = now + 15 * oneDayMs
        )
        assertEquals(AgreementValidityState.EXPIRING_SOON, expiringDoc.validityState(now))
        assertEquals(15L, expiringDoc.daysRemaining(now))

        val expiredDoc = RentAgreementDoc(
            renterId = 1,
            pdfBase64 = "JVBERi0=",
            endDateMs = now - 5 * oneDayMs
        )
        assertEquals(AgreementValidityState.EXPIRED, expiredDoc.validityState(now))
        assertTrue((expiredDoc.daysRemaining(now) ?: 0L) < 0L)

        val emptyDoc = RentAgreementDoc(renterId = 1)
        assertFalse(emptyDoc.hasDocument)
        assertEquals(AgreementValidityState.NOT_UPLOADED, emptyDoc.validityState(now))
    }

    @Test
    fun `computeEndDateFromMonths computes 11-month agreement end date properly`() {
        val (endDateStr, endDateMs) = RentAgreementPdfUtils.computeEndDateFromMonths("01 Nov 2026", 11)
        assertEquals("30 Sep 2027", endDateStr)
        assertTrue(endDateMs > 0L)
        assertEquals(endDateMs, RentAgreementPdfUtils.parseDisplayDateToMs(endDateStr))
    }

    @Test
    fun `vacate request status helpers reflect pending approved declined and cancelled states`() {
        val pending = VacateRequestItem(requestId = "v1", status = "PENDING")
        assertTrue(pending.isPending)
        assertFalse(pending.isApproved)
        assertFalse(pending.isDeclined)
        assertFalse(pending.isCancelled)

        val approved = VacateRequestItem(requestId = "v2", status = "APPROVED")
        assertTrue(approved.isApproved)
        assertFalse(approved.isPending)

        val declined = VacateRequestItem(requestId = "v3", status = "DECLINED")
        assertTrue(declined.isDeclined)
        assertFalse(declined.isPending)

        val cancelled = VacateRequestItem(requestId = "v4", status = "CANCELLED")
        assertTrue(cancelled.isCancelled)
        assertFalse(cancelled.isPending)
    }
}
