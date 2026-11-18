package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.example.data.model.RenterEntity
import com.example.ui.components.RenterCard
import com.example.ui.theme.RentManagerTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class RenterCardUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun narrowScreen_advanceCredit_withKycPending_staysCompactAndShowsCategory() {
        val renter = RenterEntity(
            id = 104,
            fullName = "Auto wala",
            mobileNumber = "9876543210",
            roomNumber = "ROOM 104",
            monthlyRent = 5000.0,
            moveInDate = "01 Jan 2026",
            totalSecurityAgreed = 5000.0,
            securityPaid = 5000.0,
            securityPaidDate = "01 Jan 2026",
            tenantCategory = "Family",
            currentDueBalance = -28.0,
            status = "ACTIVE"
        )

        composeTestRule.setContent {
            RentManagerTheme {
                Box(modifier = Modifier.width(328.dp)) {
                    RenterCard(
                        renter = renter,
                        bills = emptyList(),
                        onCollectClick = {},
                        onHistoryClick = {},
                        onCardClick = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("Auto wala").assertIsDisplayed()
        composeTestRule.onNodeWithText("ROOM 104").assertIsDisplayed()
        composeTestRule.onNodeWithText("• Family").assertIsDisplayed()
        composeTestRule.onNodeWithText("KYC Pending").assertIsDisplayed()
        composeTestRule.onNodeWithText("ADVANCE: ₹28").assertIsDisplayed()

        val cardBounds = composeTestRule.onNodeWithTag("renter_card_104").getUnclippedBoundsInRoot()
        assertTrue(
            "Expected compact card height <= 160.dp but was ${cardBounds.height}",
            cardBounds.height <= 160.dp
        )
    }
}
