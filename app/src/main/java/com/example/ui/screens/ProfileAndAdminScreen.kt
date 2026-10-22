package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.local.TournamentEntity
import com.example.data.local.TournamentMatchEntity
import com.example.data.local.TournamentResultEntity
import com.example.data.local.UserEntity
import com.example.data.local.WalletDepositEntity
import com.example.data.local.WalletSettingsEntity
import com.example.data.local.WalletWithdrawalEntity
import com.example.ui.components.AdminDepositRequestCard
import com.example.ui.components.AdminHomeBannersCard
import com.example.ui.components.AdminWalletSettingsCard
import com.example.ui.components.AdminWithdrawalRequestCard
import com.example.ui.components.AdvancedMatchResultsDialog
import com.example.ui.components.CancelMatchDialog
import com.example.ui.components.CancelTournamentDialog
import com.example.ui.components.CompletePayoutDialog
import com.example.ui.components.RejectDepositDialog
import com.example.ui.components.RejectWithdrawalDialog
import java.util.UUID
import com.example.ui.theme.BooyahGold
import com.example.ui.theme.CardDark
import com.example.ui.theme.CardElevated
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FireOrange
import com.example.ui.theme.FlameYellow
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.LocalThemeMode
import com.example.ui.theme.OutlineBorder
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusNeutral
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.ThemeManager
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.VoidBlack
import com.example.ui.viewmodel.ArenaXViewModel
import com.example.util.DateTimeUtils
import com.example.util.RosterCodec

@Composable
fun ProfileAndAdminScreen(viewModel: ArenaXViewModel) {
    val appColors = LocalAppColors.current
    val currentThemeMode = LocalThemeMode.current
    val currentUser by viewModel.currentUser.collectAsState()
    val allTournaments by viewModel.allTournaments.collectAsState()
    val allMatches by viewModel.allMatches.collectAsState()
    val allTickets by viewModel.allTickets.collectAsState()
    val allHomeBanners by viewModel.allHomeBanners.collectAsState()
    val walletSettings by viewModel.walletSettings.collectAsState()
    val allDeposits by viewModel.allDeposits.collectAsState()
    val allWithdrawals by viewModel.allWithdrawals.collectAsState()

    var showEditProfileDialog by remember { mutableStateOf(false) }
    var selectedTournamentForRoomMgmt by remember { mutableStateOf<TournamentEntity?>(null) }
    var selectedMatchForRoomMgmt by remember { mutableStateOf<TournamentMatchEntity?>(null) }
    var selectedTournamentForResults by remember { mutableStateOf<TournamentEntity?>(null) }
    var selectedTournamentForRoster by remember { mutableStateOf<TournamentEntity?>(null) }

    var depositFilter by remember { mutableStateOf("ALL") }
    var withdrawalFilter by remember { mutableStateOf("ALL") }
    var depositToReject by remember { mutableStateOf<WalletDepositEntity?>(null) }
    var withdrawalToComplete by remember { mutableStateOf<WalletWithdrawalEntity?>(null) }
    var withdrawalToReject by remember { mutableStateOf<WalletWithdrawalEntity?>(null) }
    var tournamentToCancel by remember { mutableStateOf<TournamentEntity?>(null) }
    var matchToCancel by remember { mutableStateOf<TournamentMatchEntity?>(null) }

    currentUser?.let { user ->
        val isOrganizer = user.role == "ORGANIZER" || user.role == "ADMIN"
        val isAdmin = user.role == "ADMIN"

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(appColors.background)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(8.dp))
                // Minimalist Profile Card with Authenticated Role
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = appColors.card),
                    border = androidx.compose.foundation.BorderStroke(1.dp, appColors.border),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(CircleShape)
                                        .background(appColors.cardElevated)
                                        .border(1.5.dp, FireOrange, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = user.freeFireIgn.take(2).uppercase(),
                                        fontWeight = FontWeight.Black,
                                        color = FireOrange,
                                        fontSize = 18.sp
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = user.fullName,
                                            fontWeight = FontWeight.Black,
                                            color = appColors.textPrimary,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(
                                                    when {
                                                        isAdmin -> StatusError.copy(alpha = 0.2f)
                                                        isOrganizer -> ElectricCyan.copy(alpha = 0.2f)
                                                        else -> FireOrange.copy(alpha = 0.15f)
                                                    }
                                                )
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                                .testTag("profile_role_badge")
                                        ) {
                                            Text(
                                                text = when {
                                                    isAdmin -> "Staff Admin"
                                                    isOrganizer -> "Organizer"
                                                    else -> "Player"
                                                },
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Black,
                                                color = when {
                                                    isAdmin -> StatusError
                                                    isOrganizer -> ElectricCyan
                                                    else -> FireOrange
                                                }
                                            )
                                        }
                                    }

                                    Text(
                                        text = "IGN: ${user.freeFireIgn} • UID: ${user.freeFireUid}",
                                        color = appColors.textSecondary,
                                        fontSize = 12.sp
                                    )
                                    Text(
                                        text = "Squad: ${user.teamName}",
                                        color = appColors.textTertiary,
                                        fontSize = 11.sp
                                    )
                                }
                            }

                            IconButton(
                                onClick = { showEditProfileDialog = true },
                                modifier = Modifier.testTag("btn_edit_profile")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit Profile", tint = appColors.textSecondary, modifier = Modifier.size(18.dp))
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Player Stats Matrix
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(appColors.cardElevated)
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            StatBox(label = "Matches", value = "${user.totalMatches}", color = appColors.textPrimary)
                            StatBox(label = "Booyahs", value = "${user.booyahCount}", color = BooyahGold)
                            StatBox(label = "Total Kills", value = "${user.totalKills}", color = FireOrange)
                            val winRate = if (user.totalMatches > 0) ((user.booyahCount.toDouble() / user.totalMatches) * 100).toInt() else 0
                            StatBox(label = "Win Rate", value = "$winRate%", color = StatusSuccess)
                        }
                    }
                }
            }

            // SECTION 2: APP THEME & APPEARANCE SELECTION CARD
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("card_theme_settings"),
                    colors = CardDefaults.cardColors(containerColor = appColors.card),
                    border = androidx.compose.foundation.BorderStroke(1.dp, appColors.border),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Palette,
                                    contentDescription = null,
                                    tint = FireOrange,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "APP THEME & APPEARANCE",
                                    fontWeight = FontWeight.Black,
                                    color = appColors.textPrimary,
                                    fontSize = 12.sp,
                                    letterSpacing = 0.5.sp
                                )
                            }
                            Text(
                                text = when (currentThemeMode) {
                                    ThemeMode.LIGHT -> "Light"
                                    ThemeMode.DARK -> "Dark"
                                    ThemeMode.SYSTEM -> "System Default"
                                },
                                fontWeight = FontWeight.Bold,
                                color = FireOrange,
                                fontSize = 11.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                ThemeMode.LIGHT to "LIGHT",
                                ThemeMode.DARK to "DARK",
                                ThemeMode.SYSTEM to "SYSTEM"
                            ).forEach { (mode, label) ->
                                val isSelected = currentThemeMode == mode
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) FireOrange else appColors.cardElevated)
                                        .border(1.dp, if (isSelected) FireOrange else appColors.border, RoundedCornerShape(8.dp))
                                        .clickable { ThemeManager.setThemeMode(mode) }
                                        .padding(vertical = 8.dp)
                                        .testTag("theme_option_${label.lowercase()}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        fontWeight = FontWeight.Black,
                                        color = if (isSelected) androidx.compose.ui.graphics.Color.White else appColors.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // SECTION 4 & 12: CUSTOM ROOM MANAGEMENT (Dedicated section for Organizers/Admins)
            if (isOrganizer) {
                item {
                    Text(
                        text = "CUSTOM ROOM MANAGEMENT",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Black,
                            color = ElectricCyan,
                            letterSpacing = 1.sp
                        )
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Manage confidential custom room credentials and publication for tournament matches.",
                        style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary, fontSize = 11.sp)
                    )
                }

                items(allTournaments) { tour ->
                    val tourMatches = allMatches.filter { it.tournamentId == tour.id }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
                        border = androidx.compose.foundation.BorderStroke(1.dp, appColors.border)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = tour.name,
                                fontWeight = FontWeight.Bold,
                                color = appColors.textPrimary,
                                fontSize = 14.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${tour.mode} • ${tour.mapName} • ${tourMatches.size} Match(es)",
                                color = appColors.textSecondary,
                                fontSize = 11.sp
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { selectedTournamentForRoomMgmt = tour },
                                    colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                        .testTag("btn_room_mgmt_${tour.id}")
                                ) {
                                    Icon(Icons.Default.Key, contentDescription = null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("MANAGE ROOMS", fontWeight = FontWeight.Black, color = androidx.compose.ui.graphics.Color.White, fontSize = 11.sp, maxLines = 1)
                                }

                                Button(
                                    onClick = { selectedTournamentForResults = tour },
                                    colors = ButtonDefaults.buttonColors(containerColor = appColors.card),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, appColors.border),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                        .testTag("btn_record_results_${tour.id}")
                                ) {
                                    Text("RECORD RESULTS", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 11.sp, maxLines = 1)
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            OutlinedButton(
                                onClick = {
                                    selectedTournamentForRoster = tour
                                    viewModel.syncRegistrationsForTournament(tour.id)
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(36.dp)
                                    .testTag("btn_view_roster_${tour.id}")
                            ) {
                                Icon(Icons.Default.Group, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("VIEW REGISTERED ROSTER & PARTICIPANTS", fontWeight = FontWeight.Bold, color = ElectricCyan, fontSize = 11.sp, maxLines = 1)
                            }

                            if (tour.status != "CANCELLED" && tour.status != "COMPLETED") {
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedButton(
                                    onClick = { tournamentToCancel = tour },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusError),
                                    border = BorderStroke(1.dp, StatusError.copy(alpha = 0.7f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(36.dp)
                                        .testTag("btn_cancel_tour_${tour.id}")
                                ) {
                                    Icon(Icons.Default.Cancel, contentDescription = null, tint = StatusError, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("CANCEL TOURNAMENT & REFUND", fontWeight = FontWeight.Bold, color = StatusError, fontSize = 11.sp, maxLines = 1)
                                }
                            }

                            if (tourMatches.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                tourMatches.forEach { match ->
                                    val startIST = DateTimeUtils.formatTimeIST(match.startTimeMillis)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 2.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "• ${match.name} ($startIST)",
                                            fontSize = 11.sp,
                                            color = appColors.textSecondary
                                        )

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(3.dp))
                                                    .background(
                                                        if (match.status == "ABANDONED" || match.status == "CANCELLED") StatusError.copy(alpha = 0.2f)
                                                        else if (match.isRoomPublished) StatusSuccess.copy(alpha = 0.2f)
                                                        else StatusWarning.copy(alpha = 0.2f)
                                                    )
                                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                                            ) {
                                                Text(
                                                    text = if (match.status == "ABANDONED" || match.status == "CANCELLED") "CANCELLED"
                                                    else if (match.isRoomPublished) "PUBLISHED"
                                                    else "CONFIDENTIAL",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (match.status == "ABANDONED" || match.status == "CANCELLED") StatusError
                                                    else if (match.isRoomPublished) StatusSuccess
                                                    else StatusWarning
                                                )
                                            }

                                            if (match.status != "ABANDONED" && match.status != "CANCELLED" && match.status != "COMPLETED" && tour.status != "CANCELLED") {
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "CANCEL",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = StatusError,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(3.dp))
                                                        .clickable { matchToCancel = match }
                                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                                        .testTag("btn_cancel_match_${match.id}")
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ORGANIZER / ADMIN CREATION CALLOUT
            if (isOrganizer) {
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = { viewModel.showCreateTournamentDialog.value = true },
                        colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag("btn_host_new_tournament")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = androidx.compose.ui.graphics.Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("HOST NEW TOURNAMENT & MATCH SCHEDULE", fontWeight = FontWeight.Black, color = androidx.compose.ui.graphics.Color.White)
                    }
                }
            }

            // PROMOTIONAL BANNERS MANAGEMENT (ADMIN & ORGANIZER)
            if (isOrganizer) {
                // 0. Promotional Banners Management
                item {
                    AdminHomeBannersCard(
                        banners = allHomeBanners,
                        tournaments = allTournaments,
                        onUploadBannerImage = { ctx, uri, onDone ->
                            viewModel.uploadImageFromUri(ctx, uri, "home_banners", onDone)
                        },
                        onCreateBanner = { imageUrl, title, subtitle, prizePoolAc, entryFeeAc, targetTournamentId, displayOrder, isActive ->
                            viewModel.createHomeBanner(
                                com.example.data.local.HomeBannerEntity(
                                    id = UUID.randomUUID().toString(),
                                    imageUrl = imageUrl,
                                    title = title,
                                    subtitle = subtitle,
                                    prizePoolAc = prizePoolAc,
                                    entryFeeAc = entryFeeAc,
                                    targetTournamentId = targetTournamentId,
                                    displayOrder = displayOrder,
                                    isActive = isActive
                                )
                            )
                        },
                        onUpdateBanner = { updated -> viewModel.updateHomeBanner(updated) },
                        onDeleteBanner = { bannerId -> viewModel.deleteHomeBanner(bannerId) }
                    )
                }
            }

            // ADMIN FINANCIAL SUITE: WALLET SETTINGS, DEPOSITS, WITHDRAWALS & TICKETS
            if (isAdmin) {
                // 1. Admin Manual UPI Payment Configuration Card
                item {
                    AdminWalletSettingsCard(
                        settings = walletSettings ?: WalletSettingsEntity(),
                        onUploadQrImage = { ctx, uri, onDone ->
                            viewModel.uploadImageFromUri(ctx, uri, "admin_qr", onDone)
                        },
                        onSave = { updated -> viewModel.updateWalletSettings(updated) }
                    )
                }

                // 2. Admin Manual UPI Deposit Request Management
                item {
                    val pendingCount = allDeposits.count { it.status == "PENDING" }
                    Column {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Payment,
                                    contentDescription = null,
                                    tint = FireOrange,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "ADMIN: MANUAL UPI DEPOSITS (${allDeposits.size})",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Black,
                                        color = FireOrange,
                                        letterSpacing = 1.sp
                                    )
                                )
                            }
                            if (pendingCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(StatusWarning.copy(alpha = 0.2f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "$pendingCount PENDING",
                                        color = StatusWarning,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val depFilters = listOf(
                                "ALL" to "All (${allDeposits.size})",
                                "PENDING" to "Pending ($pendingCount)",
                                "APPROVED" to "Approved (${allDeposits.count { it.status == "APPROVED" }})",
                                "REJECTED" to "Rejected (${allDeposits.count { it.status == "REJECTED" }})"
                            )
                            items(depFilters) { (filterKey, label) ->
                                val isSelected = depositFilter == filterKey
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { depositFilter = filterKey },
                                    label = {
                                        Text(
                                            text = label,
                                            fontSize = 10.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = FireOrange,
                                        selectedLabelColor = androidx.compose.ui.graphics.Color.White,
                                        containerColor = appColors.cardElevated,
                                        labelColor = appColors.textSecondary
                                    ),
                                    border = BorderStroke(1.dp, if (isSelected) FireOrange else appColors.border),
                                    modifier = Modifier.testTag("chip_dep_filter_${filterKey.lowercase()}")
                                )
                            }
                        }
                    }
                }

                val filteredDeposits = when (depositFilter) {
                    "PENDING" -> allDeposits.filter { it.status == "PENDING" }
                    "APPROVED" -> allDeposits.filter { it.status == "APPROVED" }
                    "REJECTED" -> allDeposits.filter { it.status == "REJECTED" }
                    else -> allDeposits
                }

                if (filteredDeposits.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
                            border = BorderStroke(1.dp, appColors.border)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No deposit requests in this category.",
                                    color = appColors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                } else {
                    items(filteredDeposits) { dep ->
                        AdminDepositRequestCard(
                            deposit = dep,
                            onApprove = { viewModel.approveDeposit(dep.id) },
                            onReject = { depositToReject = dep }
                        )
                    }
                }

                // 3. Admin Manual Withdrawal Request Management
                item {
                    val activeWthCount = allWithdrawals.count { it.status == "PENDING" || it.status == "PROCESSING" }
                    Column {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.AccountBalanceWallet,
                                    contentDescription = null,
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "ADMIN: MANUAL WITHDRAWALS (${allWithdrawals.size})",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Black,
                                        color = ElectricCyan,
                                        letterSpacing = 1.sp
                                    )
                                )
                            }
                            if (activeWthCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(ElectricCyan.copy(alpha = 0.2f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "$activeWthCount ACTIVE",
                                        color = ElectricCyan,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val wthFilters = listOf(
                                "ALL" to "All (${allWithdrawals.size})",
                                "PENDING" to "Pending (${allWithdrawals.count { it.status == "PENDING" }})",
                                "PROCESSING" to "Processing (${allWithdrawals.count { it.status == "PROCESSING" }})",
                                "COMPLETED" to "Completed (${allWithdrawals.count { it.status == "COMPLETED" }})",
                                "REJECTED" to "Rejected (${allWithdrawals.count { it.status == "REJECTED" }})"
                            )
                            items(wthFilters) { (filterKey, label) ->
                                val isSelected = withdrawalFilter == filterKey
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { withdrawalFilter = filterKey },
                                    label = {
                                        Text(
                                            text = label,
                                            fontSize = 10.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ElectricCyan,
                                        selectedLabelColor = VoidBlack,
                                        containerColor = appColors.cardElevated,
                                        labelColor = appColors.textSecondary
                                    ),
                                    border = BorderStroke(1.dp, if (isSelected) ElectricCyan else appColors.border),
                                    modifier = Modifier.testTag("chip_wth_filter_${filterKey.lowercase()}")
                                )
                            }
                        }
                    }
                }

                val filteredWithdrawals = when (withdrawalFilter) {
                    "PENDING" -> allWithdrawals.filter { it.status == "PENDING" }
                    "PROCESSING" -> allWithdrawals.filter { it.status == "PROCESSING" }
                    "COMPLETED" -> allWithdrawals.filter { it.status == "COMPLETED" }
                    "REJECTED" -> allWithdrawals.filter { it.status == "REJECTED" }
                    else -> allWithdrawals
                }

                if (filteredWithdrawals.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
                            border = BorderStroke(1.dp, appColors.border)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No withdrawal requests in this category.",
                                    color = appColors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                } else {
                    items(filteredWithdrawals) { wth ->
                        AdminWithdrawalRequestCard(
                            withdrawal = wth,
                            onMarkProcessing = { viewModel.markWithdrawalProcessing(wth.id) },
                            onCompletePayout = { withdrawalToComplete = wth },
                            onReject = { withdrawalToReject = wth }
                        )
                    }
                }

                // 4. Administrator: Support Tickets
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "ADMINISTRATOR: SUPPORT TICKETS (${allTickets.size})",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Black,
                            color = StatusError,
                            letterSpacing = 1.sp
                        )
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }

                items(allTickets) { ticket ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = appColors.card),
                        border = BorderStroke(1.dp, appColors.border)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(text = "${ticket.userName} • ${ticket.category}", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 12.sp)
                                Text(text = ticket.title, color = appColors.textSecondary, fontSize = 11.sp)
                            }

                            if (ticket.status != "RESOLVED") {
                                Button(
                                    onClick = { viewModel.updateTicketStatus(ticket.id, "RESOLVED") },
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text("RESOLVE", fontWeight = FontWeight.Bold, color = VoidBlack, fontSize = 10.sp)
                                }
                            } else {
                                Text(text = "RESOLVED", color = StatusSuccess, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // Standard Player Organizer Accreditation Info
            if (!isOrganizer) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
                        border = androidx.compose.foundation.BorderStroke(1.dp, appColors.border)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Security, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Organizer Accreditation", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 13.sp)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "To host Free Fire tournaments, create custom rooms, and configure per-kill bounties on Revora, request verified organizer access via Support Desk.",
                                style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary, fontSize = 11.sp)
                            )
                        }
                    }
                }
            }

            // Logout Option
            item {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { viewModel.logout() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("btn_logout"),
                    border = androidx.compose.foundation.BorderStroke(1.dp, appColors.border),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Logout, contentDescription = null, tint = StatusError, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("LOG OUT OF REVORA", color = StatusError, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Spacer(modifier = Modifier.height(30.dp))
            }
        }
    }

    // Modal: Edit Gaming Profile
    if (showEditProfileDialog && currentUser != null) {
        val user = currentUser!!
        var ign by remember { mutableStateOf(user.freeFireIgn) }
        var uid by remember { mutableStateOf(user.freeFireUid) }
        var mode by remember { mutableStateOf(user.preferredMode) }
        var team by remember { mutableStateOf(user.teamName) }

        Dialog(onDismissRequest = { showEditProfileDialog = false }) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, appColors.border, RoundedCornerShape(16.dp)),
                color = appColors.surface
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(text = "UPDATE GAMING PROFILE", fontWeight = FontWeight.Black, color = appColors.textPrimary, style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = ign,
                        onValueChange = { ign = it },
                        label = { Text("Free Fire IGN") },
                        modifier = Modifier.fillMaxWidth().testTag("input_edit_ign"),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = FireOrange, unfocusedBorderColor = appColors.border, focusedTextColor = appColors.textPrimary, unfocusedTextColor = appColors.textPrimary)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = uid,
                        onValueChange = { uid = it },
                        label = { Text("Free Fire UID") },
                        modifier = Modifier.fillMaxWidth().testTag("input_edit_uid"),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = FireOrange, unfocusedBorderColor = appColors.border, focusedTextColor = appColors.textPrimary, unfocusedTextColor = appColors.textPrimary)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = team,
                        onValueChange = { team = it },
                        label = { Text("Squad / Team Name") },
                        modifier = Modifier.fillMaxWidth().testTag("input_edit_team"),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = FireOrange, unfocusedBorderColor = appColors.border, focusedTextColor = appColors.textPrimary, unfocusedTextColor = appColors.textPrimary)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { showEditProfileDialog = false }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = appColors.cardElevated)) {
                            Text("CANCEL", color = appColors.textSecondary)
                        }
                        Button(
                            onClick = {
                                viewModel.updateProfile(ign, uid, mode, team)
                                showEditProfileDialog = false
                            },
                            modifier = Modifier.weight(1f).testTag("btn_save_profile"),
                            colors = ButtonDefaults.buttonColors(containerColor = FireOrange)
                        ) {
                            Text("SAVE", fontWeight = FontWeight.Black, color = androidx.compose.ui.graphics.Color.White)
                        }
                    }
                }
            }
        }
    }

    // Modal: Custom Room Management for Tournament Matches (Section 4)
    selectedTournamentForRoomMgmt?.let { tour ->
        val matches = allMatches.filter { it.tournamentId == tour.id }
        var selectedMatchId by remember { mutableStateOf(matches.firstOrNull()?.id ?: "") }
        val activeMatch = matches.firstOrNull { it.id == selectedMatchId } ?: matches.firstOrNull()

        var roomId by remember { mutableStateOf(activeMatch?.roomId ?: tour.roomId ?: "") }
        var roomPass by remember { mutableStateOf(activeMatch?.roomPassword ?: tour.roomPassword ?: "") }
        var isPublished by remember { mutableStateOf(activeMatch?.isRoomPublished ?: tour.roomReleased) }

        Dialog(onDismissRequest = { selectedTournamentForRoomMgmt = null }) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.96f)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, appColors.border, RoundedCornerShape(16.dp)),
                color = appColors.surface
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "CUSTOM ROOM MANAGEMENT",
                        fontWeight = FontWeight.Black,
                        color = appColors.textPrimary,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(text = tour.name, color = FireOrange, fontSize = 12.sp, fontWeight = FontWeight.Bold)

                    Spacer(modifier = Modifier.height(10.dp))

                    // Match Selector if multiple matches exist
                    if (matches.size > 1) {
                        Text(text = "Select Match to Configure:", color = appColors.textSecondary, fontSize = 11.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            matches.forEach { m ->
                                val isSelected = m.id == activeMatch?.id
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isSelected) FireOrange else appColors.cardElevated)
                                        .clickable {
                                            selectedMatchId = m.id
                                            roomId = m.roomId ?: ""
                                            roomPass = m.roomPassword ?: ""
                                            isPublished = m.isRoomPublished
                                        }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "M#${m.matchNumber}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) androidx.compose.ui.graphics.Color.White else appColors.textSecondary
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    OutlinedTextField(
                        value = roomId,
                        onValueChange = { roomId = it },
                        label = { Text("Free Fire Custom Room ID") },
                        modifier = Modifier.fillMaxWidth().testTag("input_manage_room_id"),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = FireOrange, unfocusedBorderColor = appColors.border, focusedTextColor = appColors.textPrimary, unfocusedTextColor = appColors.textPrimary)
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = roomPass,
                        onValueChange = { roomPass = it },
                        label = { Text("Custom Room Password") },
                        modifier = Modifier.fillMaxWidth().testTag("input_manage_room_pass"),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = FireOrange, unfocusedBorderColor = appColors.border, focusedTextColor = appColors.textPrimary, unfocusedTextColor = appColors.textPrimary)
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Publish Room Credentials", fontWeight = FontWeight.Bold, color = appColors.textPrimary, fontSize = 12.sp)
                            Text("Only verified registered players can view", color = appColors.textSecondary, fontSize = 10.sp)
                        }
                        Switch(
                            checked = isPublished,
                            onCheckedChange = { isPublished = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = androidx.compose.ui.graphics.Color.White, checkedTrackColor = FireOrange)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { selectedTournamentForRoomMgmt = null }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = appColors.cardElevated)) {
                            Text("CANCEL", color = appColors.textSecondary)
                        }

                        Button(
                            onClick = {
                                if (activeMatch != null) {
                                    viewModel.updateMatchRoom(
                                        matchId = activeMatch.id,
                                        roomId = roomId,
                                        roomPassword = roomPass,
                                        isPublished = isPublished,
                                        status = if (isPublished) "READY" else "CREATED"
                                    )
                                }
                                viewModel.publishRoom(tour.id, roomId, roomPass)
                                selectedTournamentForRoomMgmt = null
                            },
                            modifier = Modifier.weight(1f).testTag("btn_save_room_credentials"),
                            colors = ButtonDefaults.buttonColors(containerColor = FireOrange)
                        ) {
                            Text("SAVE ROOM", fontWeight = FontWeight.Black, color = androidx.compose.ui.graphics.Color.White)
                        }
                    }
                }
            }
        }
    }

    // Modal: Record Results & Per-Player AC Rewards (Advanced Match Results)
    selectedTournamentForResults?.let { tour ->
        AdvancedMatchResultsDialog(
            tournament = tour,
            viewModel = viewModel,
            onDismiss = { selectedTournamentForResults = null }
        )
    }

    depositToReject?.let { dep ->
            RejectDepositDialog(
                deposit = dep,
                onDismiss = { depositToReject = null },
                onConfirm = { reason ->
                    viewModel.rejectDeposit(dep.id, reason)
                    depositToReject = null
                }
            )
        }

        withdrawalToComplete?.let { wth ->
            CompletePayoutDialog(
                withdrawal = wth,
                onDismiss = { withdrawalToComplete = null },
                onConfirm = { payoutUtr ->
                    viewModel.completeWithdrawalPayout(wth.id, payoutUtr)
                    withdrawalToComplete = null
                }
            )
        }

        withdrawalToReject?.let { wth ->
            RejectWithdrawalDialog(
                withdrawal = wth,
                onDismiss = { withdrawalToReject = null },
                onConfirm = { reason ->
                    viewModel.rejectWithdrawal(wth.id, reason)
                    withdrawalToReject = null
                }
            )
        }

        tournamentToCancel?.let { tour ->
            CancelTournamentDialog(
                tournament = tour,
                onDismiss = { tournamentToCancel = null },
                onConfirm = { reason ->
                    viewModel.cancelTournament(tour.id, reason) { _, _ ->
                        tournamentToCancel = null
                    }
                }
            )
        }

        matchToCancel?.let { match ->
            CancelMatchDialog(
                match = match,
                onDismiss = { matchToCancel = null },
                onConfirm = { reason ->
                    viewModel.cancelMatch(match.id, match.tournamentId, reason) { _, _ ->
                        matchToCancel = null
                    }
                }
            )
        }

        selectedTournamentForRoster?.let { tour ->
            AdminTournamentRosterDialog(
                tournament = tour,
                viewModel = viewModel,
                onDismiss = { selectedTournamentForRoster = null }
            )
        }
}

@Composable
private fun AdminTournamentRosterDialog(
    tournament: TournamentEntity,
    viewModel: ArenaXViewModel,
    onDismiss: () -> Unit
) {
    val appColors = LocalAppColors.current
    val registrations by viewModel.getRegistrationsForTournament(tournament.id).collectAsState(initial = emptyList())

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, appColors.border, RoundedCornerShape(16.dp)),
            color = appColors.surface
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "REGISTERED PARTICIPANTS",
                            fontWeight = FontWeight.Black,
                            color = appColors.textPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${tournament.name} (${tournament.mode}) • ${registrations.size}/${tournament.maxSlots} Slots",
                            color = FireOrange,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (registrations.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No teams or players have registered for this tournament yet.",
                            color = appColors.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(registrations) { reg ->
                            val regTime = DateTimeUtils.formatTimeIST(reg.registeredAt)
                            val decodedRoster = remember(reg.teammateIgnList, reg.playerIgn, reg.playerUid) {
                                RosterCodec.decodeRoster(
                                    rawContactPhone = reg.teammateIgnList,
                                    fallbackCaptainIgn = reg.playerIgn,
                                    fallbackCaptainUid = reg.playerUid
                                )
                            }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = appColors.card),
                                border = BorderStroke(1.dp, appColors.border),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Slot #${reg.slotNumber} • ${reg.teamName}",
                                            fontWeight = FontWeight.Black,
                                            color = ElectricCyan,
                                            fontSize = 12.sp
                                        )
                                        Text(
                                            text = "${reg.paymentStatus} (${reg.status})",
                                            fontWeight = FontWeight.Bold,
                                            color = if (reg.status == "CONFIRMED") StatusSuccess else StatusWarning,
                                            fontSize = 10.sp
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))

                                    Text(
                                        text = "Captain: ${decodedRoster.captain.ign} (UID: ${decodedRoster.captain.uid})",
                                        color = appColors.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )

                                    if (decodedRoster.participants.size > 1) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "Roster (${decodedRoster.participants.size} players): ${decodedRoster.toDisplaySummary()}",
                                            color = appColors.textSecondary,
                                            fontSize = 11.sp
                                        )
                                    } else if (reg.teammateIgnList.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "Roster: ${decodedRoster.toDisplaySummary()}",
                                            color = appColors.textSecondary,
                                            fontSize = 11.sp
                                        )
                                    }

                                    if (decodedRoster.contactPhone.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "Contact: ${decodedRoster.contactPhone}",
                                            color = appColors.textTertiary,
                                            fontSize = 10.sp
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))

                                    Text(
                                        text = "Registered: $regTime • Ref: ${reg.transactionRef}",
                                        color = appColors.textTertiary,
                                        fontSize = 9.sp
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().testTag("btn_close_roster_dialog"),
                    colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("CLOSE", fontWeight = FontWeight.Black, color = androidx.compose.ui.graphics.Color.White)
                }
            }
        }
    }
}

@Composable
private fun StatBox(label: String, value: String, color: androidx.compose.ui.graphics.Color = TextPrimary) {
    val appColors = LocalAppColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black, color = color))
        Text(text = label, style = MaterialTheme.typography.labelSmall.copy(color = appColors.textSecondary, fontSize = 10.sp))
    }
}
