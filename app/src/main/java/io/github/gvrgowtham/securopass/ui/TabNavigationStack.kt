package io.github.gvrgowtham.securopass.ui

enum class MainTab {
    PASSWORDS,
    HEALTH,
    SETTINGS
}

/**
 * Deduplicated tab back-stack for Android bottom-bar navigation.
 *
 * - Navigating to [homeTab] resets the stack to `[homeTab]` so pressing system Back on the
 *   home tab exits the app naturally.
 * - Navigating to a secondary tab moves it to the top of the stack (preserving prior visit order
 *   without unbounded duplicates).
 * - Pressing system Back pops the top tab until only [homeTab] remains.
 */
data class TabNavigationStack(
    val entries: List<MainTab> = listOf(MainTab.PASSWORDS),
    val homeTab: MainTab = MainTab.PASSWORDS
) {
    val current: MainTab
        get() = entries.lastOrNull() ?: homeTab

    val canPopBack: Boolean
        get() = entries.size > 1

    fun navigateTo(tab: MainTab): TabNavigationStack {
        if (tab == current) return this
        if (tab == homeTab) return copy(entries = listOf(homeTab))
        val deduped = entries.filterNot { it == tab }
        return copy(entries = deduped + tab)
    }

    fun popBack(): TabNavigationStack? {
        if (!canPopBack) return null
        return copy(entries = entries.dropLast(1))
    }
}
