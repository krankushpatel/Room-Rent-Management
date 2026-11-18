package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.data.model.BillEntity
import com.example.data.model.MeterSubmissionItem
import com.example.data.model.RenterEntity
import com.example.ui.screens.RenterMeterTab
import com.example.ui.theme.RentManagerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class RenterMeterTabTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun rejectedSubmission_staysOnSameMonth_andAllowsSwitchingBillTypeAndSubmitting() {
        val renter = RenterEntity(
            id = 12,
            fullName = "Vikram Singh",
            mobileNumber = "9876543210",
            roomNumber = "204",
            monthlyRent = 6000.0,
            moveInDate = "01 Sep 2026",
            totalSecurityAgreed = 6000.0,
            securityPaid = 6000.0,
            securityPaidDate = "01 Sep 2026",
            initialElectricityMeter = 100.0,
            electricityUnitRate = 8.0,
            fixedWaterCharge = 100.0,
            status = "ACTIVE"
        )
        val septBill = BillEntity(
            id = 1,
            renterId = 12,
            renterName = "Vikram Singh",
            roomNumber = "204",
            billMonthYear = "September 2026",
            rentAmount = 6000.0,
            currentElectricityMeter = 150.0,
            totalBillAmount = 6500.0,
            createdDate = 1000L
        )
        val rejectedOct = MeterSubmissionItem(
            submissionId = "sub_oct_rej",
            ownerUid = "owner_1",
            renterUid = "renter_1",
            renterId = 12,
            renterName = "Vikram Singh",
            roomNumber = "204",
            billMonthYear = "October 2026",
            previousReading = 150.0,
            currentReading = 200.0,
            status = "REJECTED",
            rejectionReason = "Unclear meter photo",
            createdAt = 2000L
        )

        var submittedMonth = ""
        var submittedBillType = ""
        var submittedReading = 0.0

        composeTestRule.setContent {
            RentManagerTheme {
                RenterMeterTab(
                    renter = renter,
                    bills = listOf(septBill),
                    submissions = listOf(rejectedOct),
                    selectedLanguage = "EN",
                    isSubmitting = false,
                    onSubmitReading = { month, reading, billType, _, _ ->
                        submittedMonth = month
                        submittedReading = reading
                        submittedBillType = billType
                    }
                )
            }
        }

        // Rejected same-month alert banner and both bill type selectors must be visible
        composeTestRule.onNodeWithTag("renter_rejected_month_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("renter_bill_type_combined").assertIsDisplayed()
        composeTestRule.onNodeWithTag("renter_bill_type_utility").assertIsDisplayed()
        composeTestRule.onNodeWithTag("renter_month_dropdown_btn").assertIsDisplayed()

        // Toggle bill type to Utility Only
        composeTestRule.onNodeWithTag("renter_bill_type_utility").performClick()

        // Enter new reading >= 150.0 and submit
        composeTestRule.onNodeWithTag("renter_current_reading_input").performScrollTo().performTextInput("210")
        composeTestRule.onNodeWithTag("renter_submit_meter_btn").performScrollTo().performClick()

        assertEquals("October 2026", submittedMonth)
        assertEquals("UTILITY_ONLY", submittedBillType)
        assertEquals(210.0, submittedReading, 0.01)
    }
}
