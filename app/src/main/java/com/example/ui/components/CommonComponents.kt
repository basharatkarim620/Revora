package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.TournamentEntity
import com.example.data.local.UserEntity
import com.example.ui.theme.BooyahGold
import com.example.ui.theme.CardDark
import com.example.ui.theme.CardElevated
import com.example.ui.theme.CharcoalDark
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FireOrange
import com.example.ui.theme.FlameYellow
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.OutlineBorder
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusNeutral
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VoidBlack
import com.example.util.DateTimeUtils

@Composable
fun RevoraLogoMark(
    modifier: Modifier = Modifier,
    sizeDp: Int = 38
) {
    Image(
        painter = painterResource(id = R.drawable.ic_revora_logo),
        contentDescription = "Revora Logo",
        modifier = modifier.size(sizeDp.dp)
    )
}

@Composable
fun ArenaXLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    cornerRadius: Dp = 10.dp
) {
    Image(
        painter = painterResource(id = R.drawable.ic_revora_logo),
        contentDescription = "Revora Logo",
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
    )
}

@Composable
fun ArenaXTopBar(
    user: UserEntity?,
    onNotificationClick: () -> Unit,
    onRoleBadgeClick: () -> Unit,
    onWalletClick: () -> Unit = {},
    unreadNotificationCount: Int = 0
) {
    val appColors = com.example.ui.theme.LocalAppColors.current
    Surface(
        color = appColors.background,
        tonalElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Left: Brand Logo & Title
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    RevoraLogoMark(sizeDp = 34)
                    Spacer(modifier = Modifier.width(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "REV",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Black,
                                color = appColors.textPrimary,
                                letterSpacing = 1.4.sp
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = "ORA",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Black,
                                color = appColors.primaryAction,
                                letterSpacing = 1.4.sp
                            ),
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Right: Clean unboxed coin balance & notification icon
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (user != null) {
                        val coins = kotlin.math.round(user.walletBalance).toInt()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(appColors.primaryAction.copy(alpha = 0.10f))
                                .clickable { onWalletClick() }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                .testTag("top_bar_wallet_pill")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountBalanceWallet,
                                contentDescription = "Coins",
                                tint = appColors.primaryAction,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "$coins AC",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = appColors.textPrimary
                                )
                            )
                        }
                    }

                    IconButton(
                        onClick = onNotificationClick,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(appColors.cardElevated)
                            .testTag("top_bar_notifications_btn")
                    ) {
                        if (unreadNotificationCount > 0) {
                            BadgedBox(
                                badge = {
                                    Badge(
                                        containerColor = appColors.primaryAction,
                                        contentColor = Color.White
                                    ) {
                                        Text(
                                            text = if (unreadNotificationCount > 9) "9+" else unreadNotificationCount.toString(),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = "Notifications ($unreadNotificationCount unread)",
                                    tint = appColors.primaryAction,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = "Notifications",
                                tint = appColors.textPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(appColors.divider)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TournamentCard(
    tournament: TournamentEntity,
    isJoined: Boolean,
    onCardClick: () -> Unit,
    onJoinClick: () -> Unit,
    modifier: Modifier = Modifier,
    isHeroCard: Boolean = false
) {
    val appColors = com.example.ui.theme.LocalAppColors.current
    val slotProgress = (tournament.registeredSlots.toFloat() / tournament.maxSlots.coerceAtLeast(1)).coerceIn(0f, 1f)
    val matchDateFormatted = DateTimeUtils.formatDateIST(tournament.matchTimeMillis)
    val matchTimeFormatted = DateTimeUtils.formatTimeIST(tournament.matchTimeMillis)
    val isFeatured = isHeroCard || tournament.prizePool >= 1000.0
    val prizePoolAc = kotlin.math.round(tournament.prizePool).toInt()
    val entryFeeAc = kotlin.math.round(tournament.entryFee).toInt()
    val perKillAc = kotlin.math.round(if (tournament.rewardPerKill > 0.0) tournament.rewardPerKill else tournament.perKillPrize).toInt()
    val normalizedThumb = com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(tournament.bannerUrl)
    val modeDisplayLabel = when {
        tournament.mode.contains("SQUAD", ignoreCase = true) -> "Squad"
        tournament.mode.contains("DUO", ignoreCase = true) -> "Duo"
        else -> "Solo"
    }
    val subModeLabel = when {
        tournament.format.contains("CLASH", ignoreCase = true) ||
            tournament.format.contains("CS", ignoreCase = true) ||
            tournament.mode.contains("CS", ignoreCase = true) ||
            tournament.game.contains("CLASH", ignoreCase = true) ->
            "CS ${modeDisplayLabel.uppercase()}"
        else -> "BR ${modeDisplayLabel.uppercase()}"
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onCardClick() }
            .testTag("tournament_card_${tournament.id}"),
        colors = CardDefaults.cardColors(containerColor = appColors.surface),
        border = BorderStroke(
            width = if (isFeatured) 1.dp else 0.75.dp,
            color = if (isFeatured) appColors.primaryAction.copy(alpha = 0.55f) else appColors.border
        ),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isFeatured) 2.dp else 1.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (isHeroCard || normalizedThumb.isNotBlank() && isFeatured) {
                // Hero Featured Card Banner Header (Figma Col 7 Top Card)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(142.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFF0E1520),
                                        Color(0xFF162235),
                                        appColors.primaryAction.copy(alpha = 0.24f)
                                    )
                                )
                            )
                    )
                    if (normalizedThumb.isNotBlank()) {
                        RevoraNetworkImage(
                            rawUrlOrPath = normalizedThumb,
                            contentDescription = tournament.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 20.dp)
                        ) {
                            RevoraLogoMark(sizeDp = 76)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = if (normalizedThumb.isNotBlank()) 0.18f else 0.28f),
                                        Color(0xFF0B0E14).copy(alpha = 0.92f)
                                    )
                                )
                            )
                    )

                    // Top Pills Row: BR SQUAD / MAP + Status
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(BooyahGold.copy(alpha = 0.18f))
                                    .border(0.75.dp, BooyahGold.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = subModeLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = BooyahGold,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 9.sp
                                    ),
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = "/",
                                color = Color.White.copy(alpha = 0.45f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = tournament.mapName.uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = TextPrimary,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    maxLines = 1
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))
                        StatusChip(status = tournament.status)
                    }

                    // Bottom Overlay Title + Organizer
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = tournament.name,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Black,
                                color = Color.White,
                                fontSize = 17.sp,
                                lineHeight = 21.sp
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(appColors.primaryAction),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tournament.organizerName.take(1).uppercase().ifBlank { "R" },
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                            Text(
                                text = "Hosted by ${tournament.organizerName}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = Color(0xFFBAC4D4),
                                    fontSize = 11.5.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                // Compact Horizontal Thumbnail + Title Row (Figma Col 7 More Tournaments)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 92.dp, height = 74.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color(0xFF101826),
                                        Color(0xFF19283D),
                                        appColors.primaryAction.copy(alpha = 0.25f)
                                    )
                                )
                            )
                            .border(0.75.dp, appColors.border, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (normalizedThumb.isNotBlank()) {
                            RevoraNetworkImage(
                                rawUrlOrPath = normalizedThumb,
                                contentDescription = tournament.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            RevoraLogoMark(sizeDp = 34)
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(5.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.Black.copy(alpha = 0.72f))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = tournament.mapName.uppercase(),
                                color = Color.White,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = tournament.name,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = appColors.textPrimary,
                                    fontSize = 14.sp
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 6.dp)
                            )
                            StatusChip(status = tournament.status)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(15.dp)
                                    .clip(CircleShape)
                                    .background(appColors.primaryAction.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tournament.organizerName.take(1).uppercase().ifBlank { "R" },
                                    color = appColors.primaryAction,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                            Text(
                                text = "Hosted by ${tournament.organizerName}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = appColors.textSecondary,
                                    fontSize = 11.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ModeBadge(mode = tournament.mode)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(appColors.cardElevated)
                                    .padding(horizontal = 7.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = subModeLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = appColors.textSecondary,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Metrics + Schedule + CTA Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StatMiniBox(
                        icon = Icons.Default.EmojiEvents,
                        label = "PRIZE POOL",
                        value = "$prizePoolAc AC",
                        valueColor = appColors.primaryAction,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .width(0.5.dp)
                            .height(28.dp)
                            .background(appColors.divider)
                    )
                    StatMiniBox(
                        icon = Icons.Default.MilitaryTech,
                        label = "PER KILL",
                        value = if (perKillAc > 0) "$perKillAc AC" else "No Per-Kill",
                        valueColor = if (perKillAc > 0) appColors.textPrimary else appColors.textSecondary,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp)
                    )
                    Box(
                        modifier = Modifier
                            .width(0.5.dp)
                            .height(28.dp)
                            .background(appColors.divider)
                    )
                    StatMiniBox(
                        icon = Icons.Default.Paid,
                        label = "ENTRY FEE",
                        value = if (entryFeeAc == 0) "FREE" else "$entryFeeAc AC",
                        valueColor = if (entryFeeAc == 0) StatusSuccess else appColors.textPrimary,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Slots, Date, and Time Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.People,
                            contentDescription = "Slots",
                            tint = appColors.textSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${tournament.registeredSlots} / ${tournament.maxSlots} Slots",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = appColors.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp
                            )
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = matchDateFormatted,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = appColors.textSecondary,
                                fontSize = 11.sp
                            )
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = "Match Time",
                                tint = appColors.textTertiary,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = matchTimeFormatted,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = appColors.textSecondary,
                                    fontSize = 11.sp
                                )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(7.dp))

                LinearProgressIndicator(
                    progress = { slotProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = if (slotProgress >= 1f) StatusError else appColors.primaryAction,
                    trackColor = appColors.cardElevated
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Footer Row: Mode Badge Pill + Action CTA Button
                val hasReleasedCredentials = !tournament.roomId.isNullOrBlank() && !tournament.roomPassword.isNullOrBlank()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = appColors.cardElevated,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.75.dp, appColors.border)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.People,
                                contentDescription = null,
                                tint = appColors.textSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = modeDisplayLabel,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = appColors.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.5.sp
                                )
                            )
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        when {
                            isJoined && hasReleasedCredentials -> {
                                Button(
                                    onClick = onCardClick,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = StatusSuccess,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("btn_joined_${tournament.id}")
                                ) {
                                    Icon(
                                        imageVector = com.example.ui.theme.RevoraIcons.RoomCredentials,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "VIEW CREDENTIALS",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Black
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }

                            isJoined -> {
                                Button(
                                    onClick = onCardClick,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = appColors.primaryAction.copy(alpha = 0.14f),
                                        contentColor = appColors.primaryAction
                                    ),
                                    border = BorderStroke(1.dp, appColors.primaryAction.copy(alpha = 0.45f)),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("btn_joined_${tournament.id}")
                                ) {
                                    Icon(
                                        imageVector = com.example.ui.theme.RevoraIcons.WaitingCredentials,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "WAITING CREDENTIALS",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            tournament.status == "COMPLETED" -> {
                                Button(
                                    onClick = onCardClick,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = appColors.cardElevated,
                                        contentColor = appColors.textSecondary
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "VIEW RESULTS",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                }
                            }

                            tournament.status == "FULL" || tournament.registeredSlots >= tournament.maxSlots -> {
                                Button(
                                    onClick = onCardClick,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = StatusError.copy(alpha = 0.14f),
                                        contentColor = StatusError
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "SLOTS FULL",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                }
                            }

                            tournament.status == "REGISTRATION_OPEN" || tournament.status == "OPEN" || tournament.status == "UPCOMING" -> {
                                Button(
                                    onClick = onJoinClick,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = appColors.primaryAction,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("btn_join_${tournament.id}")
                                ) {
                                    Text(
                                        text = if (entryFeeAc == 0) "JOIN TOURNAMENT • FREE ->" else "JOIN TOURNAMENT ->",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Black,
                                            letterSpacing = 0.4.sp
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }

                            else -> {
                                Button(
                                    onClick = onCardClick,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = appColors.cardElevated,
                                        contentColor = appColors.textSecondary
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = tournament.status.replace("_", " "),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold
                                        )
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

@Composable
fun StatusChip(status: String) {
    val (bgColor, textColor, label) = when (status) {
        "REGISTRATION_OPEN", "OPEN" -> Triple(StatusSuccess.copy(alpha = 0.18f), StatusSuccess, "OPEN")
        "UPCOMING" -> Triple(FlameYellow.copy(alpha = 0.18f), FlameYellow, "UPCOMING")
        "ONGOING", "LIVE" -> Triple(FireOrange.copy(alpha = 0.22f), FireOrange, "LIVE")
        "FULL" -> Triple(StatusError.copy(alpha = 0.18f), StatusError, "FULL")
        "COMPLETED" -> Triple(StatusNeutral.copy(alpha = 0.18f), StatusNeutral, "ENDED")
        else -> Triple(CardElevated, TextSecondary, status)
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = textColor,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp
            ),
            maxLines = 1
        )
    }
}

@Composable
fun ModeBadge(mode: String) {
    val badgeColor = when (mode.uppercase()) {
        "SQUAD" -> FireOrange
        "DUO" -> ElectricCyan
        else -> FlameYellow
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(badgeColor.copy(alpha = 0.18f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = mode.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                color = badgeColor,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp
            ),
            maxLines = 1
        )
    }
}

/**
 * Revora 2026 De-Boxed Metric Item:
 * Renders a clean typography-first metric without a nested rectangular card container.
 */
@Composable
fun StatMiniBox(
    icon: ImageVector,
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val appColors = com.example.ui.theme.LocalAppColors.current
    Column(
        modifier = modifier.padding(vertical = 2.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = valueColor,
                modifier = Modifier.size(12.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = appColors.textTertiary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                color = valueColor,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun RevoraMetricStrip(
    metrics: List<Triple<String, String, Color>>,
    modifier: Modifier = Modifier
) {
    val appColors = com.example.ui.theme.LocalAppColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        metrics.forEachIndexed { index, (label, value, color) ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = if (index == 0) 0.dp else 10.dp)
            ) {
                Text(
                    text = label.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = appColors.textTertiary,
                        fontWeight = FontWeight.Medium
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = color,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
            if (index < metrics.lastIndex) {
                Box(
                    modifier = Modifier
                        .width(0.5.dp)
                        .height(28.dp)
                        .background(appColors.divider)
                )
            }
        }
    }
}

@Composable
fun RevoraOfflineFallbackBanner(
    isVisible: Boolean,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (!isVisible) return
    val appColors = com.example.ui.theme.LocalAppColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(StatusWarning.copy(alpha = 0.12f))
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("revora_offline_fallback_banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Offline Fallback Data",
                style = MaterialTheme.typography.labelLarge.copy(
                    color = StatusWarning,
                    fontWeight = FontWeight.Bold
                )
            )
            Text(
                text = "Showing cached competitive data. Reconnect to sync live rank and mission progress.",
                style = MaterialTheme.typography.bodySmall.copy(
                    color = appColors.textSecondary
                )
            )
        }
        if (onRetry != null) {
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "Retry",
                style = MaterialTheme.typography.labelLarge.copy(
                    color = appColors.primaryAction,
                    fontWeight = FontWeight.Bold
                ),
                modifier = Modifier
                    .clickable { onRetry() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("btn_retry_ranked_sync")
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    val appColors = com.example.ui.theme.LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                color = appColors.textPrimary
            ),
            modifier = Modifier.weight(1f, fill = false)
        )

        if (actionText != null && onActionClick != null) {
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = actionText,
                style = MaterialTheme.typography.labelLarge.copy(
                    color = appColors.primaryAction,
                    fontWeight = FontWeight.SemiBold
                ),
                modifier = Modifier.clickable { onActionClick() }
            )
        }
    }
}

fun formatTimestamp(millis: Long): String {
    return DateTimeUtils.formatDateTimeIST(millis)
}

fun copyToClipboard(context: android.content.Context, text: String, label: String = "Revora") {
    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
    val clip = android.content.ClipData.newPlainText(label, text)
    clipboard?.setPrimaryClip(clip)
}


