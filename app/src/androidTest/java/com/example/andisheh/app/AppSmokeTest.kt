package com.example.andisheh.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.andisheh.MainActivity
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppSmokeTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun floatingNavShowsAllFiveTabs() {
        listOf("کاربران", "گفتگو", "خانه", "پیامک", "تنظیمات").forEach { label ->
            assertTrue("tab $label", rule.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty())
        }
    }
}
