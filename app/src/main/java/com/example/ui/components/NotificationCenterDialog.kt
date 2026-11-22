package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.TeamEntity
import com.example.data.local.UserNotificationEntity
import com.example.data.remote.SupabaseConfig
import com.example.ui.theme.*
import com.example.util.DateTimeUtils

/**
 * Revora v1.2 — Simplified In-App Notification Center.
 * System-level push notifications (tournaments, room releases, join requests, friend requests,
 * wallet updates, announcements) remain active via Firebase FCM and Android system notification settings.
 * Chat-specific mute controls live inside the 3-dot menu of Global Chat, Squad Chat, and Direct Chat.
 */
@Composable
fun NotificationCenterDialog(
    notifications: List<UserNotificationEntity> = emptyList(),
    unreadCount: Int = 0,
    onMarkAsRead: (String) -> Unit = {},
    onMarkAllAsRead: () -> Unit = {},
    onMarkAllReadClick: () -> Unit = {},
    onNotificationClick: (UserNotificationEntity) -> Unit = {},
    onClearAll: () -> Unit = {},
    onNavigateDeepLink: (String) -> Unit = {},
    userSquads: List<TeamEntity> = emptyList(),
    directPeers: List<String> = emptyList(),
    onSyncPreferences: ((SupabaseConfig.NotificationPreferencesState) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val appColors = LocalAppColors.current
    val prefs by SupabaseConfig.notificationPreferences.collectAsState()

    // Ensure system-level push alerts remain enabled while preserving per-chat 3-dot mute choices
    LaunchedEffect(Unit) {
        if (!prefs.masterPushEnabled || !prefs.tournamentNotificationsEnabled || !prefs.systemAnnouncementsEnabled) {
            val updated = prefs.copy(
                masterPushEnabled = true,
                tournamentNotificationsEnabled = true,
                systemAnnouncementsEnabled = true
            )
            SupabaseConfig.updateNotificationPreferences(updated, context)
            onSyncPreferences?.invoke(updated)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(min = 340.dp, max = 640.dp)
                .testTag("notification_center_dialog"),
            colors = CardDefaults.cardColors(containerColor = appColors.surface),
            border = BorderStroke(1.5.dp, FireOrange.copy(alpha = 0.6f)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = "Notifications",
                            tint = FireOrange,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "NOTIFICATIONS",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    color = appColors.textPrimary
                                )
                                if (unreadCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .background(FireOrange, RoundedCornerShape(6.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "$unreadCount NEW",
                                            color = Color.White,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 9.sp
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "Tournaments, room releases, squad & friend alerts",
                                color = appColors.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (notifications.any { !it.isRead } || unreadCount > 0) {
                            TextButton(
                                onClick = {
                                    onMarkAllAsRead()
                                    onMarkAllReadClick()
                                },
                                modifier = Modifier.testTag("btn_mark_all_notifications_read")
                            ) {
                                Text(
                                    text = "Mark all read",
                                    color = ElectricCyan,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("btn_close_notification_center")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = appColors.textSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = appColors.divider)
                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (notifications.isEmpty()) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.card),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 36.dp, horizontal = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = null,
                                    tint = appColors.textSecondary.copy(alpha = 0.6f),
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "You're all caught up!",
                                    fontWeight = FontWeight.Bold,
                                    color = appColors.textPrimary,
                                    fontSize = 14.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Tournament updates, room credentials, squad requests, and wallet alerts will appear here.",
                                    color = appColors.textSecondary,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                    } else {
                        notifications.forEach { item ->
                            val isUnread = !item.isRead
                            val accent = when (item.notificationType.uppercase()) {
                                "TOURNAMENT", "ROOM", "MATCH" -> BooyahGold
                                "SQUAD", "TEAM", "FRIEND" -> ElectricCyan
                                "WALLET", "DEPOSIT", "WITHDRAW", "REWARD" -> NeonGreen
                                "SUPPORT" -> FireOrange
                                else -> FireOrange
                            }
                            val icon = when (item.notificationType.uppercase()) {
                                "TOURNAMENT", "ROOM", "MATCH" -> Icons.Default.EmojiEvents
                                "SQUAD", "TEAM", "FRIEND" -> Icons.Default.Group
                                "WALLET", "DEPOSIT", "WITHDRAW", "REWARD" -> Icons.Default.CheckCircle
                                "SUPPORT" -> Icons.Default.SupportAgent
                                else -> Icons.Default.Campaign
                            }
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onMarkAsRead(item.id)
                                        onNotificationClick(item)
                                        if (item.destination.isNotBlank()) {
                                            onNavigateDeepLink(item.destination)
                                        }
                                    }
                                    .testTag("notification_item_${item.id}"),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isUnread) appColors.cardElevated else appColors.card
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (isUnread) accent.copy(alpha = 0.55f) else appColors.border
                                ),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(accent.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = item.title,
                                                fontWeight = if (isUnread) FontWeight.Black else FontWeight.Bold,
                                                color = appColors.textPrimary,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (isUnread) {
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(FireOrange)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = item.body,
                                            color = appColors.textSecondary,
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = DateTimeUtils.formatDateTimeIST(item.createdAt),
                                            color = appColors.textTertiary,
                                            fontSize = 9.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().testTag("btn_save_notification_settings"),
                    colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("CLOSE", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                }
            }
        }
    }
}
