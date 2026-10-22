package com.example

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToLog
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainActivityLaunchTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun testMainActivityComposesAndIdles() {
        assertNotNull(composeTestRule.activity)
        ShadowLooper.idleMainLooper()
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().printToLog("COMPOSE_TREE")
    }

    @Test
    @Config(qualifiers = "xxhdpi")
    fun testMainActivityLaunchOnXxhdpi() {
        assertNotNull(composeTestRule.activity)
        ShadowLooper.idleMainLooper()
        composeTestRule.waitForIdle()
    }

    @Test
    @Config(qualifiers = "xxxhdpi")
    fun testMainActivityLaunchOnXxxhdpi() {
        assertNotNull(composeTestRule.activity)
        ShadowLooper.idleMainLooper()
        composeTestRule.waitForIdle()
    }
}
