package com.example.ui.theme

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SportsKabaddi
import androidx.compose.material.icons.filled.SportsMma
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Revora Version 2.2 — Unified Professional Competitive Esports Icon Family.
 * Provides paired Outlined (inactive) and Filled (active) navigation icons,
 * 14 Match Mode icons, Squad & Player Role icons, Championship & Admin Control Center icons,
 * and Google Messages-inspired messaging icons.
 */
object RevoraIcons {
    // 5 Primary Bottom Navigation Destinations (Filled Active + Outlined Inactive)
    val Home: ImageVector = Icons.Filled.Home
    val HomeOutlined: ImageVector = Icons.Outlined.Home

    val Matches: ImageVector = Icons.Filled.SportsEsports
    val MatchesOutlined: ImageVector = Icons.Outlined.SportsEsports

    val Chat: ImageVector = Icons.AutoMirrored.Filled.Chat
    val ChatOutlined: ImageVector = Icons.AutoMirrored.Outlined.Chat

    val Wallet: ImageVector = Icons.Filled.AccountBalanceWallet
    val WalletOutlined: ImageVector = Icons.Outlined.AccountBalanceWallet

    val Profile: ImageVector = Icons.Filled.Person
    val ProfileOutlined: ImageVector = Icons.Outlined.Person

    // Legacy aliases preserved for compatibility
    val Tournaments: ImageVector = Icons.Filled.EmojiEvents
    val TournamentsOutlined: ImageVector = Icons.Outlined.EmojiEvents
    val MyMatches: ImageVector = Icons.Filled.SportsEsports
    val ControlCenter: ImageVector = Icons.Filled.AdminPanelSettings

    // Competitive & Championship
    val Trophy: ImageVector = Icons.Filled.EmojiEvents
    val Championship: ImageVector = Icons.Filled.WorkspacePremium
    val Medal: ImageVector = Icons.Filled.MilitaryTech
    val Leaderboard: ImageVector = Icons.Filled.Leaderboard
    val Scoring: ImageVector = Icons.Filled.SportsScore
    val RoomCredentials: ImageVector = Icons.Filled.Key
    val WaitingCredentials: ImageVector = Icons.Filled.Lock
    val Schedule: ImageVector = Icons.Filled.Schedule
    val Rules: ImageVector = Icons.Filled.Gavel
    val Star: ImageVector = Icons.Filled.Star
    val Verified: ImageVector = Icons.Filled.Verified

    // Squad, Roles & Social Discovery
    val Squad: ImageVector = Icons.Filled.Groups
    val FindTeam: ImageVector = Icons.Filled.PersonSearch
    val RecruitPlayers: ImageVector = Icons.Filled.GroupAdd
    val FriendRequests: ImageVector = Icons.Filled.PersonAdd
    val GlobalChat: ImageVector = Icons.Filled.Public
    val PersonalChat: ImageVector = Icons.Filled.Forum
    val NewMessage: ImageVector = Icons.Filled.Edit
    val SendMessage: ImageVector = Icons.AutoMirrored.Filled.Send
    val MessageSent: ImageVector = Icons.Filled.Check
    val MessageDelivered: ImageVector = Icons.Filled.DoneAll
    val Back: ImageVector = Icons.AutoMirrored.Filled.ArrowBack
    val Search: ImageVector = Icons.Filled.Search
    val BlockUser: ImageVector = Icons.Filled.Block

    // Approved Competitive Player Roles
    val RoleAssault: ImageVector = Icons.Filled.LocalFireDepartment
    val RoleRush: ImageVector = Icons.Filled.Bolt
    val RoleSniper: ImageVector = Icons.Filled.GpsFixed
    val RoleSupport: ImageVector = Icons.Filled.Shield
    val RoleIgl: ImageVector = Icons.Filled.WorkspacePremium

    // Admin Control Center, Finance & Content
    val Deposit: ImageVector = Icons.Filled.Payment
    val Withdrawal: ImageVector = Icons.Filled.AccountBalanceWallet
    val UpiQr: ImageVector = Icons.Filled.QrCode2
    val Refund: ImageVector = Icons.AutoMirrored.Filled.ReceiptLong
    val Broadcast: ImageVector = Icons.Filled.Campaign
    val Banners: ImageVector = Icons.Filled.PhotoLibrary
    val Support: ImageVector = Icons.Filled.SupportAgent
    val Configuration: ImageVector = Icons.Filled.Tune
    val AuditLogs: ImageVector = Icons.Filled.History
    val Settings: ImageVector = Icons.Filled.Settings
    val Theme: ImageVector = Icons.Filled.Palette
    val Notifications: ImageVector = Icons.Filled.Notifications
    val NotificationsOutlined: ImageVector = Icons.Outlined.Notifications
    val Faq: ImageVector = Icons.AutoMirrored.Filled.HelpOutline
    val About: ImageVector = Icons.Filled.Info
    val Privacy: ImageVector = Icons.Filled.PrivacyTip
    val Terms: ImageVector = Icons.Filled.Description
    val Security: ImageVector = Icons.Filled.Security
    val Pending: ImageVector = Icons.Filled.HourglassTop
    val Completed: ImageVector = Icons.Filled.CheckCircle

    /**
     * Dedicated vector iconography for all 14 official Revora Match Modes.
     */
    fun iconForMatchMode(modeName: String): ImageVector {
        val lower = modeName.lowercase()
        return when {
            "headshot" in lower || "1 tap" in lower || "one tap" in lower -> Icons.Filled.GpsFixed
            "ump" in lower -> Icons.Filled.Bolt
            "free" in lower -> Icons.Filled.Star
            "rush" in lower -> Icons.Filled.LocalFireDepartment
            "survival" in lower -> Icons.Filled.Shield
            "full map" in lower || "br" in lower -> Icons.Filled.Map
            "lone wolf" in lower && "2v2" in lower -> Icons.Filled.Groups
            "lone wolf" in lower && "duo" in lower -> Icons.Filled.Groups
            "lone wolf" in lower -> Icons.Filled.SportsMma
            "cs" in lower && "4v4" in lower -> Icons.Filled.Groups
            "cs" in lower || "clash" in lower -> Icons.Filled.SportsKabaddi
            else -> Icons.Filled.Category
        }
    }

    fun iconForPlayerRole(roleName: String): ImageVector {
        return when (roleName.uppercase()) {
            "ASSAULT" -> RoleAssault
            "RUSH", "RUSHER" -> RoleRush
            "SNIPER" -> RoleSniper
            "SUPPORT" -> RoleSupport
            "IGL", "LEADER" -> RoleIgl
            else -> Squad
        }
    }
}
