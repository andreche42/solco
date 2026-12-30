package io.github.andreche42.solco

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The whole app, from its first opening to a disc on the turntable. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-w411dp-h891dp-420dpi")
class AppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun wait(text: String) = compose.waitUntil(10_000) {
        compose.mainClock.advanceTimeBy(100)
        compose.onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test fun addsADiscByHand_andRemovesIt() {
        compose.mainClock.autoAdvance = false // the disc never stops turning
        wait("Fill the first shelf")
        compose.onNodeWithText("Search by name").performClick()
        wait("Enter it by hand")
        compose.onNodeWithText("Enter it by hand").performClick()
        wait("Title")
        compose.onNodeWithText("Title").performTextInput("Demo tape")
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Add").performClick()
        wait("There is no track list for this disc.")
        compose.onNodeWithText("Write the tracks").performClick()
        wait("Add a track")
        compose.mainClock.advanceTimeBy(1000) // the page comes in
        compose.onNodeWithText("Add a track").performClick()
        compose.waitUntil(10_000) {
            compose.mainClock.advanceTimeBy(100)
            compose.onAllNodes(hasContentDescription("Title of track A1")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Title of track A1").performTextInput("A1 Intro 1:30\nB1 Outro")
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Save").performClick()
        compose.waitUntil(10_000) {
            compose.mainClock.advanceTimeBy(100)
            compose.onNodeWithContentDescription("Stop the disc").isDisplayed()
        }
        compose.mainClock.advanceTimeBy(2000) // the page comes in
        wait("Side B")
        wait("1:30")

        compose.onNodeWithContentDescription("More").performClick()
        wait("Remove from collection")
        compose.onNodeWithText("Remove from collection").performClick()
        wait("Demo tape removed")
        compose.onNodeWithText("Undo").performClick()
        wait("1 disc")
    }

    @Test fun typedCode_keepsOnlyTheDigits_andTellsWhenItIsWrong() {
        compose.mainClock.autoAdvance = false
        wait("Fill the first shelf")
        compose.onNodeWithText("Scan").performClick()
        wait("Type the code")
        compose.onNodeWithText("Type the code").performClick()
        wait("The digits printed under the bars.")
        compose.onNode(hasSetTextAction()).performTextInput("8 88837-168619")
        wait("888837168619")
        compose.onNodeWithText("Look up").performClick()
        wait(compose.activity.getString(R.string.wrong_code))
    }
}
