package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.UserEntity
import com.example.data.remote.dto.ModerationStatusDto
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusWarning
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BannedAccountScreen(
    user: UserEntity,
    moderationStatus: ModerationStatusDto,
    onCheckStatus: () -> Unit,
    onSignOut: () -> Unit
) {
    val appColors = LocalAppColors.current
    val isPermanent = moderationStatus.isPermanentBan
    val accentColor = if (isPermanent) StatusError else StatusWarning

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var isChecking by remember { mutableStateOf(false) }

    val expiresAtMs = moderationStatus.expiresAtMillis
    LaunchedEffect(moderationStatus, isPermanent, expiresAtMs) {
        if (!isPermanent && expiresAtMs != null) {
            var triggeredAutoRefresh = false
            while (true) {
                nowMs = System.currentTimeMillis()
                if (nowMs >= expiresAtMs) {
                    if (!triggeredAutoRefresh) {
                        triggeredAutoRefresh = true
                        onCheckStatus()
                    }
                    break
                }
                delay(1_000L)
            }
        }
    }

    val remainingMs = moderationStatus.remainingMillis(nowMs)
    val countdownLabel = remember(remainingMs) {
        if (remainingMs == null) null
        else {
            val totalSeconds = (remainingMs / 1000L).coerceAtLeast(0L)
            val days = totalSeconds / 86400L
            val hours = (totalSeconds % 86400L) / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            buildString {
                if (days > 0) append("${days}d ")
                append(String.format(Locale.US, "%02dh %02dm %02ds", hours, minutes, seconds))
            }
        }
    }

    val expiryFormatted = remember(expiresAtMs) {
        expiresAtMs?.let { ms ->
            runCatching {
                SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(ms))
            }.getOrNull()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp)
            .testTag("banned_account_screen"),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = appColors.surface),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPermanent) Icons.Default.Block else Icons.Default.Schedule,
                        contentDescription = if (isPermanent) "Account Permanently Banned" else "Account Temporarily Suspended",
                        tint = accentColor,
                        modifier = Modifier.size(34.dp)
                    )
                }

                Text(
                    text = if (isPermanent) "Account Permanently Banned" else "Account Temporarily Suspended",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Black,
                        color = appColors.textPrimary
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("banned_status_title")
                )

                Text(
                    text = buildString {
                        append(user.freeFireIgn.ifBlank { user.username.ifBlank { user.fullName } })
                        if (user.email.isNotBlank()) {
                            append(" • ")
                            append(user.email)
                        }
                    },
                    style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary),
                    textAlign = TextAlign.Center
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = appColors.cardElevated,
                    border = BorderStroke(1.dp, appColors.border)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "MODERATION REASON",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Black,
                                color = accentColor,
                                letterSpacing = 0.8.sp
                            )
                        )
                        Text(
                            text = moderationStatus.reason.ifBlank {
                                "Access restricted due to a violation of Revora fair-play and community rules."
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = appColors.textPrimary,
                                fontWeight = FontWeight.Medium
                            ),
                            modifier = Modifier.testTag("banned_reason_text")
                        )

                        if (!isPermanent && (countdownLabel != null || expiryFormatted != null)) {
                            HorizontalDivider(color = appColors.divider)
                            if (countdownLabel != null) {
                                Text(
                                    text = "Remaining suspension time: $countdownLabel",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = accentColor,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    modifier = Modifier.testTag("banned_countdown_text")
                                )
                            }
                            if (expiryFormatted != null) {
                                Text(
                                    text = "Scheduled unlock: $expiryFormatted",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = appColors.textSecondary
                                    )
                                )
                            }
                        } else if (isPermanent) {
                            HorizontalDivider(color = appColors.divider)
                            Text(
                                text = "Duration: Permanent restriction. Your historical stats remain archived.",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = appColors.textSecondary
                                )
                            )
                        }
                    }
                }

                Text(
                    text = "While restricted, tournament entry, wallet transactions, chat messaging, mission claims, and squad creation are disabled.",
                    style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary),
                    textAlign = TextAlign.Center
                )

                Button(
                    onClick = {
                        isChecking = true
                        onCheckStatus()
                        isChecking = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = appColors.primaryAction,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_check_moderation_status")
                ) {
                    if (isChecking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Check Account Status",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Check Account Status",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }

                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, appColors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_banned_sign_out")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = "Sign Out",
                        tint = appColors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Sign Out",
                        fontWeight = FontWeight.Bold,
                        color = appColors.textPrimary,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}
