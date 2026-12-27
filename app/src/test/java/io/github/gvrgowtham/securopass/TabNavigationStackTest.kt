package io.github.gvrgowtham.securopass

import io.github.gvrgowtham.securopass.ui.MainTab
import io.github.gvrgowtham.securopass.ui.TabNavigationStack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TabNavigationStackTest {

    @Test
    fun backStack_tracksSecondaryTabsDeduplicatesAndPopsToPasswords() {
        var stack = TabNavigationStack()
        assertEquals(MainTab.PASSWORDS, stack.current)
        assertFalse(stack.canPopBack)
        assertNull(stack.popBack())

        // Passwords -> Health -> Settings
        stack = stack.navigateTo(MainTab.HEALTH)
        assertEquals(MainTab.HEALTH, stack.current)
        assertTrue(stack.canPopBack)

        stack = stack.navigateTo(MainTab.SETTINGS)
        assertEquals(MainTab.SETTINGS, stack.current)
        assertEquals(listOf(MainTab.PASSWORDS, MainTab.HEALTH, MainTab.SETTINGS), stack.entries)

        // Switching back to Health moves it to the top without duplicating entries
        stack = stack.navigateTo(MainTab.HEALTH)
        assertEquals(listOf(MainTab.PASSWORDS, MainTab.SETTINGS, MainTab.HEALTH), stack.entries)

        // System Back pops Health -> Settings -> Passwords -> exit (null)
        stack = stack.popBack()!!
        assertEquals(MainTab.SETTINGS, stack.current)

        stack = stack.popBack()!!
        assertEquals(MainTab.PASSWORDS, stack.current)
        assertFalse(stack.canPopBack)
        assertNull(stack.popBack())
    }

    @Test
    fun navigatingToHomeTab_resetsHistorySoBackExitsCleanly() {
        val stack = TabNavigationStack()
            .navigateTo(MainTab.HEALTH)
            .navigateTo(MainTab.SETTINGS)
            .navigateTo(MainTab.PASSWORDS)

        assertEquals(listOf(MainTab.PASSWORDS), stack.entries)
        assertFalse(stack.canPopBack)
        assertNull(stack.popBack())
    }
}
