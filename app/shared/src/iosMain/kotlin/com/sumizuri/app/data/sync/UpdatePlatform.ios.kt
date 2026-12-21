package com.sumizuri.app.data.sync

import androidx.compose.runtime.Composable
import platform.UserNotifications.*

// The one notice about new chapters, which a newer one replaces.
private const val NewsNotice = "sumizuri-news"

// The check of the library while the app is closed needs a task the system schedules, which is not written yet. The app checks while it is open and shows the notice itself.
actual object UpdatePlatform {
    actual val runsInBackground: Boolean = false

    actual val noticeFromApp: Boolean = true

    actual fun plan(plan: UpdatePlan) = Unit

    actual suspend fun showNews(news: List<ChapterNews>, hideNames: Boolean) {
        if (news.isEmpty()) return
        val (head, lines) = newsWords(news, hideNames, lines = 3)
        val content = UNMutableNotificationContent()
        content.setTitle(head)
        content.setBody(lines.joinToString("\n"))
        val request = UNNotificationRequest.requestWithIdentifier(NewsNotice, content, trigger = null)
        UNUserNotificationCenter.currentNotificationCenter().addNotificationRequest(
            request,
            withCompletionHandler = null,
        )
    }

    actual fun clearNews() = UNUserNotificationCenter
        .currentNotificationCenter()
        .removeDeliveredNotificationsWithIdentifiers(listOf(NewsNotice))
}

// Notices have to be allowed by the person once, and the system asks only the first time.
@Composable
actual fun rememberNoticePermission(): () -> Unit = {
    UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(
        UNAuthorizationOptionAlert or UNAuthorizationOptionBadge,
    ) { _, _ -> }
}
