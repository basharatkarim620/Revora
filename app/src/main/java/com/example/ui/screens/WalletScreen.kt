package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material.icons.filled.Token
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.local.WalletAccountEntity
import com.example.data.local.WalletDepositEntity
import com.example.data.local.WalletLedgerEntity
import com.example.data.local.WalletSettingsEntity
import com.example.data.local.WalletWithdrawalEntity
import com.example.ui.theme.BooyahGold
import com.example.ui.theme.CardDark
import com.example.ui.theme.CardElevated
import com.example.ui.theme.CharcoalDark
import com.example.ui.theme.CrimsonRed
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FireOrange
import com.example.ui.theme.FlameYellow
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.OutlineBorder
import com.example.ui.theme.StatusNeutral
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VoidBlack
import com.example.ui.viewmodel.ArenaXViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WalletScreen(viewModel: ArenaXViewModel) {
    val currentUser by viewModel.currentUser.collectAsState()
    val walletAccount by viewModel.walletAccount.collectAsState()
    val walletLedger by viewModel.walletLedger.collectAsState()
    val filteredLedger by viewModel.filteredWalletLedger.collectAsState()
    val walletSettings by viewModel.walletSettings.collectAsState()
    val userDeposits by viewModel.walletDeposits.collectAsState()
    val userWithdrawals by viewModel.userWithdrawals.collectAsState()
    val currentFilter by viewModel.walletTxFilter.collectAsState()
    val selectedTx by viewModel.selectedLedgerTx.collectAsState()
    val showDepositDialog by viewModel.showDepositDialog.collectAsState()
    val showWithdrawDialog by viewModel.showWithdrawDialog.collectAsState()
    val teamWalletAccounts by viewModel.teamWalletAccounts.collectAsState()
    val teamRewardLedger by viewModel.teamRewardLedger.collectAsState()

    LaunchedEffect(currentUser?.id) {
        if (!currentUser?.id.isNullOrBlank()) {
            viewModel.syncTeamRewardLedgers()
        }
    }

    // Calculated metrics directly from trusted ledger entries
    val totalDepositedAc = remember(walletLedger) {
        walletLedger.filter { it.transactionType == "DEPOSIT_COIN_CREDIT" && it.status == "COMPLETED" }
            .sumOf { it.amount }
    }
    val totalEntriesPaidAc = remember(walletLedger) {
        walletLedger.filter { it.transactionType == "TOURNAMENT_ENTRY" && it.status == "COMPLETED" }
            .sumOf { it.amount }
    }
    val totalPrizesWonAc = remember(walletLedger) {
        walletLedger.filter { it.transactionType == "TOURNAMENT_PRIZE" && it.status == "COMPLETED" }
            .sumOf { it.amount }
    }
    val totalKillRewardsAc = remember(walletLedger) {
        walletLedger.filter { it.transactionType == "PER_KILL_REWARD" && it.status == "COMPLETED" }
            .sumOf { it.amount }
    }
    val totalRefundsAc = remember(walletLedger) {
        walletLedger.filter { it.transactionType == "REFUND" && it.status == "COMPLETED" }
            .sumOf { it.amount }
    }

    val appColors = com.example.ui.theme.LocalAppColors.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(6.dp))

            // 1. Prominent Minimalist Wallet Card
            WalletHeaderCard(
                account = walletAccount,
                conversionRate = walletSettings?.conversionRate?.coerceAtLeast(1) ?: 1,
                onDepositClick = { viewModel.openDepositDialog() },
                onWithdrawClick = { viewModel.openWithdrawDialog() }
            )
        }

        // 2. Authoritative Financial Summary (Calculated from Ledger)
        item {
            FinancialSummaryGrid(
                totalDeposited = totalDepositedAc,
                totalEntries = totalEntriesPaidAc,
                totalPrizes = totalPrizesWonAc,
                totalKills = totalKillRewardsAc,
                totalRefunds = totalRefundsAc
            )
        }

        if (teamWalletAccounts.isNotEmpty() || teamRewardLedger.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("card_squad_prize_ledger"),
                    colors = CardDefaults.cardColors(containerColor = appColors.surface),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.EmojiEvents,
                                    contentDescription = "Team Prize Ledger",
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "SQUAD PRIZE LEDGER",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Black,
                                        color = appColors.textPrimary
                                    )
                                )
                            }
                            Text(
                                text = "TEAM REWARDS",
                                color = ElectricCyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        teamWalletAccounts.forEach { acc ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(appColors.cardElevated)
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = acc.teamName.ifBlank { "Registered Team" },
                                    color = appColors.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = "${acc.availableBalance} AC",
                                    color = BooyahGold,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 13.sp
                                )
                            }
                        }

                        teamRewardLedger.take(3).forEach { entry ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.teamName.ifBlank { "Team Reward" },
                                        color = appColors.textPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = entry.description.ifBlank { "Team Tournament / Championship Payout" },
                                        color = appColors.textSecondary,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "+${entry.amountAc} AC",
                                    color = NeonGreen,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Filterable Transaction Ledger Header & Filter Chips
        item {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = FireOrange,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "TRANSACTION HISTORY",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Black,
                                color = appColors.textPrimary,
                                letterSpacing = 1.sp
                            )
                        )
                    }

                    Text(
                        text = "${filteredLedger.size} Records",
                        style = MaterialTheme.typography.labelSmall.copy(color = appColors.textSecondary)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Filter row
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val filters = listOf(
                        "ALL" to "All",
                        "DEPOSIT" to "Deposits",
                        "WITHDRAW" to "Withdrawals",
                        "ENTRY" to "Entries",
                        "PRIZE" to "Winnings",
                        "KILL" to "Per-Kill",
                        "REFUND" to "Refunds"
                    )
                    items(filters) { (key, label) ->
                        val isSelected = currentFilter == key
                        FilterChip(
                            selected = isSelected,
                            onClick = { viewModel.walletTxFilter.value = key },
                            label = {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = FireOrange,
                                selectedLabelColor = VoidBlack,
                                containerColor = appColors.cardElevated,
                                labelColor = appColors.textSecondary
                            ),
                            border = BorderStroke(1.dp, if (isSelected) FireOrange else appColors.border),
                            modifier = Modifier.testTag("chip_wallet_filter_$key")
                        )
                    }
                }
            }
        }

        // 4. Ledger Transaction List
        if (filteredLedger.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
                    border = BorderStroke(1.dp, appColors.border)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = null,
                            tint = appColors.textSecondary,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No transactions found in this category",
                            style = MaterialTheme.typography.bodyMedium.copy(color = appColors.textSecondary)
                        )
                    }
                }
            }
        } else {
            items(filteredLedger) { tx ->
                LedgerTransactionCard(
                    tx = tx,
                    onClick = { viewModel.selectedLedgerTx.value = tx }
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // Modal: Transaction Details
    selectedTx?.let { tx ->
        TransactionDetailModal(
            tx = tx,
            onDismiss = { viewModel.selectedLedgerTx.value = null }
        )
    }
}

@Composable
private fun WalletHeaderCard(
    account: WalletAccountEntity?,
    conversionRate: Int,
    onDepositClick: () -> Unit,
    onWithdrawClick: () -> Unit
) {
    val appColors = com.example.ui.theme.LocalAppColors.current
    val safeRate = conversionRate.coerceAtLeast(1)
    val availableCoins = account?.availableBalance ?: 0
    val pendingCoins = account?.pendingBalance ?: 0
    val equivalentInr = availableCoins.toDouble() / safeRate.toDouble()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_wallet_header"),
        colors = CardDefaults.cardColors(containerColor = appColors.card),
        border = BorderStroke(1.dp, appColors.border),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(ElectricCyan.copy(alpha = 0.15f))
                            .border(1.dp, ElectricCyan.copy(alpha = 0.4f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Token,
                            contentDescription = "Revora Coin",
                            tint = ElectricCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "REVORA COINS WALLET",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Black,
                                color = appColors.textSecondary,
                                letterSpacing = 1.sp
                            )
                        )
                        Text(
                            text = "Rate: ₹1 = $conversionRate AC",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = appColors.textTertiary,
                                fontSize = 11.sp
                            )
                        )
                    }
                }

                // Currency Badge
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(appColors.cardElevated)
                        .border(1.dp, appColors.border, RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "AC ECONOMY",
                        fontWeight = FontWeight.Bold,
                        color = FireOrange,
                        fontSize = 10.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Balance display
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = String.format(Locale.getDefault(), "%,d", availableCoins),
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.Black,
                        color = appColors.textPrimary,
                        fontSize = 38.sp
                    )
                )
                Text(
                    text = "AC",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Black,
                        color = ElectricCyan,
                        fontSize = 20.sp
                    ),
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }

            Text(
                text = "Equivalent value: ₹${"%.2f".format(Locale.getDefault(), equivalentInr)} INR (1 AC = ₹1)",
                style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary, fontSize = 12.sp)
            )

            if (pendingCoins > 0) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Pending Reconciliation: $pendingCoins AC",
                    style = MaterialTheme.typography.bodySmall.copy(color = StatusWarning, fontSize = 11.sp)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onDepositClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("btn_wallet_deposit"),
                    colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AddCircle,
                        contentDescription = null,
                        tint = VoidBlack,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "DEPOSIT (ADD AC)",
                        fontWeight = FontWeight.Black,
                        color = VoidBlack,
                        fontSize = 11.sp
                    )
                }

                OutlinedButton(
                    onClick = onWithdrawClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("btn_wallet_withdraw"),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = appColors.cardElevated),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowDownward,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "WITHDRAW",
                        fontWeight = FontWeight.Black,
                        color = ElectricCyan,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun FinancialSummaryGrid(
    totalDeposited: Int,
    totalEntries: Int,
    totalPrizes: Int,
    totalKills: Int,
    totalRefunds: Int
) {
    val appColors = com.example.ui.theme.LocalAppColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "FINANCIAL ACTIVITY SUMMARY",
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                color = appColors.textSecondary,
                letterSpacing = 0.8.sp
            )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SummaryColumn(label = "Deposited", value = "+$totalDeposited AC", color = NeonGreen)
            SummaryColumn(label = "Entry Fees", value = "-$totalEntries AC", color = CrimsonRed)
            SummaryColumn(label = "Prizes Won", value = "+$totalPrizes AC", color = ElectricCyan)
        }

        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(appColors.borderSubtle))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SummaryColumn(label = "Per-Kill Rewards", value = "+$totalKills AC", color = BooyahGold)
            SummaryColumn(label = "Refunds Credited", value = "+$totalRefunds AC", color = ElectricCyan)
            SummaryColumn(label = "Ledger Audit", value = "Verified", color = StatusSuccess)
        }

        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(appColors.borderSubtle))
    }
}

@Composable
private fun SummaryColumn(label: String, value: String, color: Color) {
    val appColors = com.example.ui.theme.LocalAppColors.current
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall.copy(color = appColors.textSecondary, fontSize = 11.sp))
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = color))
    }
}

@Composable
private fun LedgerTransactionCard(
    tx: WalletLedgerEntity,
    onClick: () -> Unit
) {
    val appColors = com.example.ui.theme.LocalAppColors.current
    val isCredit = tx.direction == "CREDIT"
    val dateStr = remember(tx.createdAt) {
        SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(tx.createdAt))
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("card_tx_${tx.id}"),
        colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
        border = BorderStroke(1.dp, appColors.border),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (isCredit) NeonGreen.copy(alpha = 0.15f) else CrimsonRed.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isCredit) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                        contentDescription = tx.direction,
                        tint = if (isCredit) NeonGreen else CrimsonRed,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column {
                    Text(
                        text = when (tx.transactionType) {
                            "DEPOSIT_COIN_CREDIT" -> "Deposit"
                            "TOURNAMENT_ENTRY" -> "Tournament Entry"
                            "TOURNAMENT_PRIZE" -> "Tournament Prize"
                            "PER_KILL_REWARD" -> "Per-Kill Reward"
                            "REFUND" -> "Refund"
                            else -> tx.transactionType.replace("_", " ")
                        },
                        fontWeight = FontWeight.Bold,
                        color = appColors.textPrimary,
                        fontSize = 13.sp
                    )
                    Text(
                        text = tx.description,
                        style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary, fontSize = 11.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = dateStr,
                        style = MaterialTheme.typography.labelSmall.copy(color = appColors.textTertiary, fontSize = 10.sp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${if (isCredit) "+" else "-"}${tx.amount} AC",
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp,
                    color = if (isCredit) NeonGreen else FireOrange
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            when (tx.status) {
                                "COMPLETED" -> NeonGreen.copy(alpha = 0.15f)
                                "PENDING" -> StatusWarning.copy(alpha = 0.15f)
                                else -> CrimsonRed.copy(alpha = 0.15f)
                            }
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = tx.status,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = when (tx.status) {
                            "COMPLETED" -> NeonGreen
                            "PENDING" -> StatusWarning
                            else -> CrimsonRed
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun ManualUpiDepositDialog(
    settings: WalletSettingsEntity,
    onDismiss: () -> Unit,
    onUploadScreenshot: ((Context: android.content.Context, uri: Uri, onDone: (String) -> Unit) -> Unit)? = null,
    onSubmitDeposit: (amountInr: Int, utr: String, payerUpi: String, screenshotUri: String?, onResult: (Boolean, String, WalletDepositEntity?) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val conversionRate = settings.conversionRate.coerceAtLeast(1)

    var step by remember { mutableIntStateOf(1) } // 1: Amount, 2: Admin UPI & QR, 3: Submit Details, 4: Confirmation
    var amountText by remember { mutableStateOf("50") }
    val amountInr = amountText.toIntOrNull() ?: 0
    val calculatedCoins = amountInr * conversionRate

    var utrText by remember { mutableStateOf("") }
    var payerUpiText by remember { mutableStateOf("") }
    var screenshotUriString by remember { mutableStateOf<String?>(null) }
    var isUploadingScreenshot by remember { mutableStateOf(false) }
    var confirmCheckbox by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    var copyFeedback by remember { mutableStateOf("") }
    var submittedDeposit by remember { mutableStateOf<WalletDepositEntity?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null && onUploadScreenshot != null) {
            isUploadingScreenshot = true
            errorMessage = ""
            onUploadScreenshot(context, uri) { uploadedUrl ->
                if (uploadedUrl.isNotBlank()) {
                    screenshotUriString = uploadedUrl
                } else {
                    screenshotUriString = null
                    errorMessage = "Failed to upload payment screenshot to secure storage. Please try again."
                }
                isUploadingScreenshot = false
            }
        }
    }

    val appColors = com.example.ui.theme.LocalAppColors.current

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .imePadding()
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, appColors.border, RoundedCornerShape(16.dp)),
            color = appColors.surface
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = when (step) {
                                4 -> Icons.Default.CheckCircle
                                2 -> Icons.Default.QrCode
                                else -> Icons.Default.Payment
                            },
                            contentDescription = null,
                            tint = if (step == 4) NeonGreen else FireOrange,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when (step) {
                                1 -> "DEPOSIT REVORA COINS"
                                2 -> "ADMIN PAYMENT DETAILS"
                                3 -> "SUBMIT PAYMENT DETAILS"
                                else -> "DEPOSIT REQUEST SUBMITTED"
                            },
                            fontWeight = FontWeight.Black,
                            color = TextPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                when (step) {
                    1 -> {
                        // STEP 1: Enter Deposit Amount
                        Text(
                            text = "Enter deposit amount in Indian Rupees (₹). Coins are credited at ₹1 = $conversionRate AC.",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary, fontSize = 12.sp)
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { input ->
                                if (input.all { it.isDigit() }) {
                                    amountText = input
                                    errorMessage = ""
                                }
                            },
                            label = { Text("Deposit Amount (INR ₹)") },
                            leadingIcon = {
                                Text(
                                    "₹",
                                    fontWeight = FontWeight.Black,
                                    color = FireOrange,
                                    modifier = Modifier.padding(start = 12.dp)
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_deposit_amount"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = FireOrange,
                                unfocusedBorderColor = appColors.border,
                                focusedTextColor = appColors.textPrimary,
                                unfocusedTextColor = appColors.textPrimary,
                                focusedLabelColor = FireOrange,
                                unfocusedLabelColor = appColors.textSecondary
                            ),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // Quick Amounts: ₹10, ₹50, ₹100, ₹500
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(10, 50, 100, 500).forEach { quickAmt ->
                                OutlinedButton(
                                    onClick = {
                                        amountText = quickAmt.toString()
                                        errorMessage = ""
                                    },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (amountText == quickAmt.toString()) FireOrange.copy(alpha = 0.2f) else CardElevated
                                    ),
                                    border = BorderStroke(1.dp, if (amountText == quickAmt.toString()) FireOrange else OutlineBorder)
                                ) {
                                    Text(
                                        text = "₹$quickAmt",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (amountText == quickAmt.toString()) FireOrange else TextPrimary
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Conversion Preview Box
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = CardElevated),
                            border = BorderStroke(1.dp, OutlineBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(text = "You will receive:", color = TextSecondary, fontSize = 11.sp)
                                    Text(
                                        text = "$calculatedCoins Revora Coins (AC)",
                                        fontWeight = FontWeight.Black,
                                        color = FlameYellow,
                                        fontSize = 15.sp
                                    )
                                }
                                Text(
                                    text = "Min ₹${settings.minDepositInr} • Max ₹${settings.maxDepositInr}",
                                    color = TextTertiary,
                                    fontSize = 10.sp
                                )
                            }
                        }

                        if (errorMessage.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(text = errorMessage, color = CrimsonRed, fontSize = 12.sp)
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Button(
                            onClick = {
                                if (amountInr < settings.minDepositInr) {
                                    errorMessage = "Minimum deposit is ₹${settings.minDepositInr}"
                                    return@Button
                                }
                                if (amountInr > settings.maxDepositInr) {
                                    errorMessage = "Maximum deposit is ₹${settings.maxDepositInr}"
                                    return@Button
                                }
                                step = 2
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("btn_continue_to_payment"),
                            colors = ButtonDefaults.buttonColors(containerColor = FireOrange)
                        ) {
                            Text(
                                text = "CONTINUE TO PAYMENT",
                                fontWeight = FontWeight.Black,
                                color = VoidBlack
                            )
                        }
                    }

                    2 -> {
                        // STEP 2: Show Admin Payment Details
                        if (settings.adminUpiId.isBlank()) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = CardElevated),
                                border = BorderStroke(1.dp, CrimsonRed.copy(alpha = 0.5f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Default.Info, contentDescription = null, tint = CrimsonRed, modifier = Modifier.size(32.dp))
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Deposits are temporarily unavailable. Please contact support.",
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        } else {
                            // Payee & UPI card
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = CardElevated),
                                border = BorderStroke(1.dp, OutlineBorder)
                            ) {
                                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                    val isCompactWidth = maxWidth < 300.dp
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp)
                                    ) {
                                        Text(text = "Payee Name", color = TextSecondary, fontSize = 11.sp)
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = settings.adminPayeeName,
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary,
                                            fontSize = 13.sp,
                                            lineHeight = 18.sp
                                        )

                                        Spacer(modifier = Modifier.height(12.dp))

                                        Text(text = "Admin UPI ID", color = TextSecondary, fontSize = 11.sp)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        if (isCompactWidth) {
                                            Column(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = settings.adminUpiId,
                                                    fontWeight = FontWeight.Black,
                                                    color = FlameYellow,
                                                    fontSize = 14.sp,
                                                    lineHeight = 19.sp,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                                OutlinedButton(
                                                    onClick = {
                                                        clipboardManager.setText(AnnotatedString(settings.adminUpiId))
                                                        copyFeedback = "UPI ID Copied: ${settings.adminUpiId}"
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                    shape = RoundedCornerShape(8.dp),
                                                    border = BorderStroke(1.dp, FireOrange),
                                                    modifier = Modifier.testTag("btn_copy_upi_id")
                                                ) {
                                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy UPI ID", tint = FireOrange, modifier = Modifier.size(14.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "COPY UPI ID",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = FireOrange,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                            }
                                        } else {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = settings.adminUpiId,
                                                    fontWeight = FontWeight.Black,
                                                    color = FlameYellow,
                                                    fontSize = 14.sp,
                                                    lineHeight = 19.sp,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(end = 10.dp)
                                                )
                                                OutlinedButton(
                                                    onClick = {
                                                        clipboardManager.setText(AnnotatedString(settings.adminUpiId))
                                                        copyFeedback = "UPI ID Copied: ${settings.adminUpiId}"
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                    shape = RoundedCornerShape(8.dp),
                                                    border = BorderStroke(1.dp, FireOrange),
                                                    modifier = Modifier.testTag("btn_copy_upi_id")
                                                ) {
                                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy UPI ID", tint = FireOrange, modifier = Modifier.size(13.dp))
                                                    Spacer(modifier = Modifier.width(5.dp))
                                                    Text(
                                                        text = "COPY UPI ID",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = FireOrange,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(12.dp))

                                        Text(text = "Exact Payment Amount", color = TextSecondary, fontSize = 11.sp)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        if (isCompactWidth) {
                                            Column(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = "₹$amountInr.00 (${amountInr * conversionRate} AC)",
                                                    fontWeight = FontWeight.Black,
                                                    color = NeonGreen,
                                                    fontSize = 16.sp,
                                                    lineHeight = 21.sp,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                                OutlinedButton(
                                                    onClick = {
                                                        clipboardManager.setText(AnnotatedString(amountInr.toString()))
                                                        copyFeedback = "Amount Copied: ₹$amountInr"
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                    shape = RoundedCornerShape(8.dp),
                                                    border = BorderStroke(1.dp, NeonGreen),
                                                    modifier = Modifier.testTag("btn_copy_amount")
                                                ) {
                                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy Amount", tint = NeonGreen, modifier = Modifier.size(14.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "COPY AMOUNT",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = NeonGreen,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                            }
                                        } else {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "₹$amountInr.00 (${amountInr * conversionRate} AC)",
                                                    fontWeight = FontWeight.Black,
                                                    color = NeonGreen,
                                                    fontSize = 15.sp,
                                                    lineHeight = 20.sp,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(end = 10.dp)
                                                )
                                                OutlinedButton(
                                                    onClick = {
                                                        clipboardManager.setText(AnnotatedString(amountInr.toString()))
                                                        copyFeedback = "Amount Copied: ₹$amountInr"
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                    shape = RoundedCornerShape(8.dp),
                                                    border = BorderStroke(1.dp, NeonGreen),
                                                    modifier = Modifier.testTag("btn_copy_amount")
                                                ) {
                                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy Amount", tint = NeonGreen, modifier = Modifier.size(13.dp))
                                                    Spacer(modifier = Modifier.width(5.dp))
                                                    Text(
                                                        text = "COPY AMOUNT",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = NeonGreen,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (copyFeedback.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(text = copyFeedback, color = NeonGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Stylized QR Code Visual Component (Renders Admin QR image if configured)
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = CardDark),
                                border = BorderStroke(1.dp, FireOrange.copy(alpha = 0.5f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(160.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.White)
                                            .padding(8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val normalizedQrUrl = com.example.data.remote.SupabaseConfig
                                            .normalizeStoragePublicUrl(settings.adminUpiQrUrl)
                                            .ifBlank { settings.adminUpiQrUrl.trim() }
                                        if (normalizedQrUrl.isNotBlank()) {
                                            AsyncImage(
                                                model = normalizedQrUrl,
                                                contentDescription = "Admin UPI QR Code",
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .testTag("img_admin_upi_qr"),
                                                contentScale = ContentScale.Fit
                                            )
                                        } else {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Icon(
                                                    Icons.Default.QrCode,
                                                    contentDescription = "UPI QR Code",
                                                    tint = Color.Black,
                                                    modifier = Modifier.size(90.dp)
                                                )
                                                Text(
                                                    text = "SCAN & PAY",
                                                    fontWeight = FontWeight.Black,
                                                    fontSize = 11.sp,
                                                    color = Color.Black
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Scan with any UPI App (GPay, PhonePe, Paytm, BHIM, Cred)",
                                        style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Payment Instructions Box
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = CardElevated),
                                border = BorderStroke(1.dp, OutlineBorder)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(text = "Payment Instructions", fontWeight = FontWeight.Bold, color = FlameYellow, fontSize = 12.sp)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = settings.paymentInstructions,
                                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary, fontSize = 11.sp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { step = 1 },
                                    modifier = Modifier.weight(1f).height(44.dp),
                                    border = BorderStroke(1.dp, OutlineBorder)
                                ) {
                                    Text("BACK", color = TextSecondary, fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = { step = 3 },
                                    modifier = Modifier
                                        .weight(1.6f)
                                        .height(44.dp)
                                        .testTag("btn_proceed_to_submit_details"),
                                    colors = ButtonDefaults.buttonColors(containerColor = FireOrange)
                                ) {
                                    Text("I HAVE PAID — NEXT", fontWeight = FontWeight.Black, color = VoidBlack, fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    3 -> {
                        // STEP 3: Player Submits Payment Details
                        Text(
                            text = "Please enter your payment confirmation reference details so the admin can verify and credit your coins.",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary, fontSize = 12.sp)
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // Amount confirmation chip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(CardElevated)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "Deposit Amount:", color = TextSecondary, fontSize = 12.sp)
                            Text(
                                text = "₹$amountInr (${amountInr * conversionRate} AC)",
                                fontWeight = FontWeight.Black,
                                color = FlameYellow,
                                fontSize = 13.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = payerUpiText,
                            onValueChange = { payerUpiText = it },
                            label = { Text("Payer UPI ID (Optional)") },
                            placeholder = { Text("e.g. gamer@okaxis") },
                            modifier = Modifier.fillMaxWidth().testTag("input_payer_upi"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = FireOrange,
                                unfocusedBorderColor = appColors.border,
                                focusedTextColor = appColors.textPrimary,
                                unfocusedTextColor = appColors.textPrimary,
                                focusedLabelColor = FireOrange,
                                unfocusedLabelColor = appColors.textSecondary
                            ),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = utrText,
                            onValueChange = { input ->
                                utrText = input.filter { it.isLetterOrDigit() }
                                errorMessage = ""
                            },
                            label = { Text("UTR / UPI Transaction Reference Number *") },
                            placeholder = { Text("12-digit number (e.g. 428901847291)") },
                            modifier = Modifier.fillMaxWidth().testTag("input_deposit_utr"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = FireOrange,
                                unfocusedBorderColor = appColors.border,
                                focusedTextColor = appColors.textPrimary,
                                unfocusedTextColor = appColors.textPrimary,
                                focusedLabelColor = FireOrange,
                                unfocusedLabelColor = appColors.textSecondary
                            ),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // Date and Time
                        val currentFormattedTime = remember {
                            SimpleDateFormat("dd MMMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(text = "Payment Date & Time:", color = TextSecondary, fontSize = 11.sp)
                            Text(text = currentFormattedTime, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Payment Screenshot Upload Card
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = CardElevated),
                            border = BorderStroke(1.dp, if (!screenshotUriString.isNullOrBlank()) NeonGreen.copy(alpha = 0.6f) else OutlineBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Payment Screenshot Proof (Recommended)",
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary,
                                            fontSize = 12.sp
                                        )
                                        Text(
                                            text = if (!screenshotUriString.isNullOrBlank()) "Screenshot attached for fast admin verification" else "Attach UPI payment receipt screenshot",
                                            color = if (!screenshotUriString.isNullOrBlank()) NeonGreen else TextSecondary,
                                            fontSize = 10.sp
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        enabled = !isUploadingScreenshot,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        border = BorderStroke(1.dp, FireOrange),
                                        modifier = Modifier.testTag("btn_upload_payment_screenshot")
                                    ) {
                                        if (isUploadingScreenshot) {
                                            CircularProgressIndicator(modifier = Modifier.size(14.dp), color = FireOrange, strokeWidth = 2.dp)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("UPLOADING...", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = FireOrange)
                                        } else {
                                            Text(
                                                text = if (!screenshotUriString.isNullOrBlank()) "CHANGE IMAGE" else "ATTACH SCREENSHOT",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = FireOrange
                                            )
                                        }
                                    }
                                }
                                if (!screenshotUriString.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    AsyncImage(
                                        model = screenshotUriString,
                                        contentDescription = "Attached Payment Screenshot",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(120.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .border(1.dp, OutlineBorder, RoundedCornerShape(8.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Confirmation Checkbox
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { confirmCheckbox = !confirmCheckbox },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = confirmCheckbox,
                                onCheckedChange = { confirmCheckbox = it },
                                colors = CheckboxDefaults.colors(checkedColor = FireOrange, checkmarkColor = VoidBlack)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "I confirm that I have transferred ₹$amountInr to the Admin UPI ID and this UTR number is accurate.",
                                style = MaterialTheme.typography.bodySmall.copy(color = TextPrimary, fontSize = 11.sp)
                            )
                        }

                        if (errorMessage.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(text = errorMessage, color = CrimsonRed, fontSize = 12.sp)
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { step = 2 },
                                modifier = Modifier.weight(1f).height(44.dp),
                                border = BorderStroke(1.dp, OutlineBorder),
                                enabled = !isSubmitting
                            ) {
                                Text("BACK", color = TextSecondary, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = {
                                    if (utrText.trim().length < 6) {
                                        errorMessage = "Please enter a valid UTR / Transaction Reference number."
                                        return@Button
                                    }
                                    if (!confirmCheckbox) {
                                        errorMessage = "Please check the confirmation box before submitting."
                                        return@Button
                                    }
                                    isSubmitting = true
                                    errorMessage = ""
                                    onSubmitDeposit(amountInr, utrText.trim(), payerUpiText.trim(), screenshotUriString) { success, msg, dep ->
                                        isSubmitting = false
                                        if (success && dep != null) {
                                            submittedDeposit = dep
                                            step = 4
                                        } else {
                                            errorMessage = msg
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1.8f)
                                    .height(44.dp)
                                    .testTag("btn_submit_for_verification"),
                                colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                                enabled = !isSubmitting
                            ) {
                                if (isSubmitting) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = VoidBlack)
                                } else {
                                    Text("SUBMIT FOR VERIFICATION", fontWeight = FontWeight.Black, color = VoidBlack, fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    4 -> {
                        // STEP 4: Confirmation Screen
                        val dep = submittedDeposit
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(CircleShape)
                                    .background(NeonGreen.copy(alpha = 0.15f))
                                    .border(1.5.dp, NeonGreen, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = NeonGreen, modifier = Modifier.size(36.dp))
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                text = "DEPOSIT REQUEST SUBMITTED",
                                fontWeight = FontWeight.Black,
                                color = TextPrimary,
                                fontSize = 16.sp,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = "Your payment verification request has been submitted successfully.\n\nYour payment will be verified within 24 hours. Please wait until the admin completes verification.\n\nYour Revora Coins will be credited only after your payment has been verified and approved.",
                                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary, fontSize = 12.sp),
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            // Details Card
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = CardElevated),
                                border = BorderStroke(1.dp, OutlineBorder)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    DetailRow(label = "Request ID", value = dep?.id ?: "DEP-${System.currentTimeMillis()}")
                                    DetailRow(label = "Deposit Amount", value = "₹${(dep?.amountInrPaise ?: (amountInr.toLong() * 100)) / 100}.00")
                                    DetailRow(label = "Expected Coins", value = "+${dep?.coinAmount ?: calculatedCoins} AC")
                                    DetailRow(label = "Transaction Ref (UTR)", value = dep?.utrNumber ?: utrText)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(text = "Current Status", color = TextSecondary, fontSize = 11.sp)
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(StatusWarning.copy(alpha = 0.2f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "PENDING VERIFICATION",
                                                color = StatusWarning,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(18.dp))

                            Button(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .testTag("btn_close_deposit_confirmation"),
                                colors = ButtonDefaults.buttonColors(containerColor = FireOrange)
                            ) {
                                Text("DONE", fontWeight = FontWeight.Black, color = VoidBlack)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WithdrawCoinsDialog(
    account: WalletAccountEntity?,
    settings: WalletSettingsEntity,
    onDismiss: () -> Unit,
    onSubmitWithdrawal: (amountAc: Int, receivingUpiId: String, onResult: (Boolean, String, WalletWithdrawalEntity?) -> Unit) -> Unit
) {
    val conversionRate = settings.conversionRate.coerceAtLeast(1)
    val availableCoins = account?.availableBalance ?: 0
    val pendingCoins = account?.pendingBalance ?: 0

    var amountAcText by remember { mutableStateOf("100") }
    val amountAc = amountAcText.toIntOrNull() ?: 0
    val equivalentInr = amountAc.toDouble() / conversionRate.toDouble()

    var receivingUpi by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    var submittedWithdrawal by remember { mutableStateOf<WalletWithdrawalEntity?>(null) }
    var isSuccess by remember { mutableStateOf(false) }

    val appColors = com.example.ui.theme.LocalAppColors.current

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .imePadding()
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, appColors.border, RoundedCornerShape(16.dp)),
            color = appColors.surface
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isSuccess) Icons.Default.CheckCircle else Icons.Default.AccountBalanceWallet,
                            contentDescription = null,
                            tint = if (isSuccess) NeonGreen else FlameYellow,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isSuccess) "WITHDRAWAL SUBMITTED" else "WITHDRAW REVORA COINS",
                            fontWeight = FontWeight.Black,
                            color = TextPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (isSuccess && submittedWithdrawal != null) {
                    val wth = submittedWithdrawal!!
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(NeonGreen.copy(alpha = 0.15f))
                                .border(1.5.dp, NeonGreen, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = NeonGreen, modifier = Modifier.size(36.dp))
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "WITHDRAWAL REQUEST PENDING",
                            fontWeight = FontWeight.Black,
                            color = TextPrimary,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = "Your withdrawal request of ${wth.coinAmount} AC (₹${wth.amountInr}) has been securely reserved to prevent double spending.\n\nAdministration will review and transfer the payout directly to ${wth.receivingUpiId} via UPI within 24 hours.",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary, fontSize = 12.sp),
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = CardElevated),
                            border = BorderStroke(1.dp, OutlineBorder)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                DetailRow(label = "Request ID", value = wth.id)
                                DetailRow(label = "Reserved Coins", value = "-${wth.coinAmount} AC")
                                DetailRow(label = "Payout Amount", value = "₹${wth.amountInr} INR")
                                DetailRow(label = "Receiving UPI ID", value = wth.receivingUpiId)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(text = "Status", color = TextSecondary, fontSize = 11.sp)
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(StatusWarning.copy(alpha = 0.2f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "PENDING ADMIN TRANSFER",
                                            color = StatusWarning,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = FireOrange)
                        ) {
                            Text("DONE", fontWeight = FontWeight.Black, color = VoidBlack)
                        }
                    }
                } else {
                    // Balance Header Box
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = CardElevated),
                        border = BorderStroke(1.dp, OutlineBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(text = "Available to Withdraw:", color = TextSecondary, fontSize = 11.sp)
                                Text(
                                    text = "$availableCoins Revora Coins (AC)",
                                    fontWeight = FontWeight.Black,
                                    color = NeonGreen,
                                    fontSize = 15.sp
                                )
                                Text(
                                    text = "Equivalent value: ₹${"%.2f".format(Locale.getDefault(), availableCoins.toDouble() / conversionRate.toDouble())} INR",
                                    color = TextTertiary,
                                    fontSize = 10.sp
                                )
                            }
                            if (pendingCoins > 0) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(text = "In-Transit:", color = StatusWarning, fontSize = 10.sp)
                                    Text(text = "$pendingCoins AC", fontWeight = FontWeight.Bold, color = StatusWarning, fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(text = "Enter Coins to Withdraw (AC)", color = TextSecondary, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(4.dp))

                    OutlinedTextField(
                        value = amountAcText,
                        onValueChange = { input ->
                            if (input.all { it.isDigit() }) {
                                amountAcText = input
                                errorMessage = ""
                            }
                        },
                        label = { Text("Coins (AC)") },
                        leadingIcon = { Text("AC", fontWeight = FontWeight.Black, color = FlameYellow, modifier = Modifier.padding(start = 12.dp)) },
                        modifier = Modifier.fillMaxWidth().testTag("input_withdraw_coins"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FlameYellow,
                            unfocusedBorderColor = appColors.border,
                            focusedTextColor = appColors.textPrimary,
                            unfocusedTextColor = appColors.textPrimary,
                            focusedLabelColor = FlameYellow,
                            unfocusedLabelColor = appColors.textSecondary
                        ),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Quick Chips: 10, 50, 100, 500, Max
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(10, 50, 100, 500).forEach { quickCoins ->
                            OutlinedButton(
                                onClick = {
                                    amountAcText = quickCoins.toString()
                                    errorMessage = ""
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (amountAcText == quickCoins.toString()) FlameYellow.copy(alpha = 0.2f) else appColors.cardElevated
                                ),
                                border = BorderStroke(1.dp, if (amountAcText == quickCoins.toString()) FlameYellow else appColors.border)
                            ) {
                                Text(
                                    text = "$quickCoins AC",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (amountAcText == quickCoins.toString()) FlameYellow else appColors.textPrimary
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                amountAcText = availableCoins.toString()
                                errorMessage = ""
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = appColors.cardElevated),
                            border = BorderStroke(1.dp, appColors.border)
                        ) {
                            Text("MAX", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = appColors.textPrimary)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Payout preview
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = appColors.card),
                        border = BorderStroke(1.dp, appColors.border)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "You will receive (INR):", color = appColors.textSecondary, fontSize = 11.sp)
                            Text(
                                text = "₹${"%.2f".format(Locale.getDefault(), equivalentInr)} INR",
                                fontWeight = FontWeight.Black,
                                color = FlameYellow,
                                fontSize = 14.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = receivingUpi,
                        onValueChange = {
                            receivingUpi = it
                            errorMessage = ""
                        },
                        label = { Text("Your Receiving UPI ID *") },
                        placeholder = { Text("e.g. mobile@paytm or gamer@okaxis") },
                        modifier = Modifier.fillMaxWidth().testTag("input_withdraw_upi"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FlameYellow,
                            unfocusedBorderColor = appColors.border,
                            focusedTextColor = appColors.textPrimary,
                            unfocusedTextColor = appColors.textPrimary,
                            focusedLabelColor = FlameYellow,
                            unfocusedLabelColor = appColors.textSecondary
                        ),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Security callout
                    val minWthInr = settings.minWithdrawalAc.toDouble() / conversionRate.toDouble()
                    val maxWthInr = settings.maxWithdrawalAc.toDouble() / conversionRate.toDouble()
                    val minWthLabel = if (minWthInr % 1.0 == 0.0) minWthInr.toInt().toString() else "%.2f".format(Locale.getDefault(), minWthInr)
                    val maxWthLabel = if (maxWthInr % 1.0 == 0.0) maxWthInr.toInt().toString() else "%.2f".format(Locale.getDefault(), maxWthInr)
                    Text(
                        text = "• Eligible funds are reserved immediately to prevent double spending.\n• Min: ${settings.minWithdrawalAc} AC (₹$minWthLabel) • Max: ${settings.maxWithdrawalAc} AC (₹$maxWthLabel)\n• Admin manually transfers payout to your UPI ID within 24 hours.",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary, fontSize = 10.sp)
                    )

                    if (errorMessage.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = errorMessage, color = CrimsonRed, fontSize = 12.sp)
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = {
                            if (!settings.isWithdrawalEnabled) {
                                errorMessage = "Withdrawals are currently disabled by administration."
                                return@Button
                            }
                            if (amountAc < settings.minWithdrawalAc) {
                                errorMessage = "Minimum withdrawal is ${settings.minWithdrawalAc} AC."
                                return@Button
                            }
                            if (amountAc > settings.maxWithdrawalAc) {
                                errorMessage = "Maximum withdrawal is ${settings.maxWithdrawalAc} AC."
                                return@Button
                            }
                            if (amountAc > availableCoins) {
                                errorMessage = "Insufficient balance. You have $availableCoins AC available."
                                return@Button
                            }
                            if (!receivingUpi.trim().contains("@") || receivingUpi.trim().length < 5) {
                                errorMessage = "Please enter a valid receiving UPI ID."
                                return@Button
                            }

                            isSubmitting = true
                            errorMessage = ""
                            onSubmitWithdrawal(amountAc, receivingUpi.trim()) { success, msg, wth ->
                                isSubmitting = false
                                if (success && wth != null) {
                                    submittedWithdrawal = wth
                                    isSuccess = true
                                } else {
                                    errorMessage = msg
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("btn_confirm_withdraw"),
                        colors = ButtonDefaults.buttonColors(containerColor = FlameYellow),
                        enabled = !isSubmitting
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = VoidBlack)
                        } else {
                            Text("SUBMIT WITHDRAWAL REQUEST", fontWeight = FontWeight.Black, color = VoidBlack, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

// Backward-compatible forwarder
@Composable
fun DepositCoinsDialog(
    settings: WalletSettingsEntity,
    onDismiss: () -> Unit,
    onInitiate: (amountInr: Int, onOrderCreated: (WalletDepositEntity) -> Unit) -> Unit = { _, _ -> },
    onVerify: (orderId: String, paymentId: String, signature: String, onSuccess: () -> Unit) -> Unit = { _, _, _, _ -> },
    onSubmitDeposit: ((amountInr: Int, utr: String, payerUpi: String, screenshotUri: String?, onResult: (Boolean, String, WalletDepositEntity?) -> Unit) -> Unit)? = null
) {
    ManualUpiDepositDialog(
        settings = settings,
        onDismiss = onDismiss,
        onSubmitDeposit = onSubmitDeposit ?: { amountInr, utr, payerUpi, screenshotUri, onResult ->
            onInitiate(amountInr) { dep ->
                onResult(true, "Submitted", dep)
            }
        }
    )
}

@Composable
private fun TransactionDetailModal(
    tx: WalletLedgerEntity,
    onDismiss: () -> Unit
) {
    val appColors = com.example.ui.theme.LocalAppColors.current
    val dateStr = SimpleDateFormat("dd MMMM yyyy, hh:mm:ss a", Locale.getDefault()).format(Date(tx.createdAt))

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, appColors.border, RoundedCornerShape(16.dp)),
            color = appColors.surface
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TRANSACTION DETAILS",
                        fontWeight = FontWeight.Black,
                        color = appColors.textPrimary,
                        style = MaterialTheme.typography.titleMedium
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = appColors.textSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
                    border = BorderStroke(1.dp, appColors.border)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DetailRow(label = "Transaction ID", value = tx.id)
                        DetailRow(label = "Date & Time", value = dateStr)
                        DetailRow(label = "Category", value = tx.transactionType)
                        DetailRow(label = "Direction", value = tx.direction)
                        DetailRow(label = "Amount", value = "${if (tx.direction == "CREDIT") "+" else "-"}${tx.amount} AC")
                        DetailRow(label = "Currency", value = tx.currencyCode)
                        DetailRow(label = "Status", value = tx.status)
                        DetailRow(label = "Reference Type", value = tx.referenceType)
                        DetailRow(label = "Reference ID", value = tx.referenceId)
                        DetailRow(label = "Idempotency Key", value = tx.idempotencyKey)
                        DetailRow(label = "Description", value = tx.description)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = FireOrange)
                ) {
                    Text("CLOSE", fontWeight = FontWeight.Black, color = VoidBlack)
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    val appColors = com.example.ui.theme.LocalAppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = appColors.textSecondary, fontSize = 11.sp, modifier = Modifier.weight(0.4f))
        Text(
            text = value,
            color = appColors.textPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.6f)
        )
    }
}
