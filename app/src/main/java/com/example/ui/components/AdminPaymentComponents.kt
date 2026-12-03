package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.local.TournamentEntity
import com.example.data.local.TournamentMatchEntity
import com.example.data.local.WalletDepositEntity
import com.example.data.local.WalletSettingsEntity
import com.example.data.local.WalletWithdrawalEntity
import com.example.ui.theme.BooyahGold
import com.example.ui.theme.CardDark
import com.example.ui.theme.CardElevated
import com.example.ui.theme.CrimsonRed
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Revora Clean Neutral-Blue Palette (Admin Specification)
// Background #FFFFFF, Cards #FAFAFA, Dividers #DBDBDB, Primary text #262626, Secondary text #737373, Primary blue #0095F6
private val AdminPureWhite = Color(0xFFFFFFFF)
private val AdminCardBackground = Color(0xFFFAFAFA)
private val AdminBorderDivider = Color(0xFFDBDBDB)
private val AdminPrimaryTextColor = Color(0xFF262626)
private val AdminSecondaryTextColor = Color(0xFF737373)
private val RevoraPrimaryBlue = Color(0xFF0095F6)

/**
 * Admin Card to configure Manual UPI payment settings (UPI ID, Payee, QR, Conversion Rates, Limits).
 */
@Composable
fun AdminWalletSettingsCard(
    settings: WalletSettingsEntity,
    onUploadQrImage: ((Context: android.content.Context, uri: Uri, onDone: (String) -> Unit) -> Unit)? = null,
    onSaveWithResult: ((WalletSettingsEntity, (Boolean, String) -> Unit) -> Unit)? = null,
    onSave: (WalletSettingsEntity) -> Unit = {}
) {
    val context = LocalContext.current
    val appColors = com.example.ui.theme.LocalAppColors.current
    var isExpanded by remember { mutableStateOf(false) }
    var isUploadingQr by remember { mutableStateOf(false) }
    var isSavingSettings by remember { mutableStateOf(false) }
    var qrStatusMessage by remember { mutableStateOf<String?>(null) }
    var qrStatusIsError by remember { mutableStateOf(false) }

    var payeeName by remember(settings) { mutableStateOf(settings.adminPayeeName) }
    var upiId by remember(settings) { mutableStateOf(settings.adminUpiId) }
    var qrUrl by remember(settings) { mutableStateOf(settings.adminUpiQrUrl) }
    var conversionRateText by remember(settings) { mutableStateOf(settings.conversionRate.toString()) }
    var minDepositText by remember(settings) { mutableStateOf(settings.minDepositInr.toString()) }
    var maxDepositText by remember(settings) { mutableStateOf(settings.maxDepositInr.toString()) }
    var minWithdrawalText by remember(settings) { mutableStateOf(settings.minWithdrawalAc.toString()) }
    var maxWithdrawalText by remember(settings) { mutableStateOf(settings.maxWithdrawalAc.toString()) }
    var isDepositEnabled by remember(settings) { mutableStateOf(settings.isDepositEnabled) }
    var isWithdrawalEnabled by remember(settings) { mutableStateOf(settings.isWithdrawalEnabled) }
    var supportEmail by remember(settings) { mutableStateOf(settings.supportEmail) }
    var whatsappUrl by remember(settings) { mutableStateOf(settings.whatsappUrl) }
    var telegramUrl by remember(settings) { mutableStateOf(settings.telegramUrl) }
    var instagramUrl by remember(settings) { mutableStateOf(settings.instagramUrl) }
    var youtubeUrl by remember(settings) { mutableStateOf(settings.youtubeUrl) }

    val qrPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null && onUploadQrImage != null) {
            val previousQrUrl = qrUrl
            isUploadingQr = true
            qrStatusMessage = null
            onUploadQrImage(context, uri) { uploadedUrl ->
                isUploadingQr = false
                val cleanUploaded = uploadedUrl.trim()
                if (cleanUploaded.isNotBlank() && !com.example.data.remote.SupabaseConfig.isLocalDeviceUri(cleanUploaded)) {
                    val rate = conversionRateText.toIntOrNull() ?: settings.conversionRate
                    val minDep = minDepositText.toIntOrNull() ?: settings.minDepositInr
                    val maxDep = maxDepositText.toIntOrNull() ?: settings.maxDepositInr
                    val minWth = minWithdrawalText.toIntOrNull() ?: settings.minWithdrawalAc
                    val maxWth = maxWithdrawalText.toIntOrNull() ?: settings.maxWithdrawalAc
                    val candidateSettings = settings.copy(
                        adminPayeeName = payeeName.trim(),
                        adminUpiId = upiId.trim(),
                        adminUpiQrUrl = cleanUploaded,
                        conversionRate = rate,
                        minDepositInr = minDep,
                        maxDepositInr = maxDep,
                        minWithdrawalAc = minWth,
                        maxWithdrawalAc = maxWth,
                        isDepositEnabled = isDepositEnabled,
                        isWithdrawalEnabled = isWithdrawalEnabled,
                        supportEmail = supportEmail.trim(),
                        whatsappUrl = whatsappUrl.trim(),
                        telegramUrl = telegramUrl.trim(),
                        instagramUrl = instagramUrl.trim(),
                        youtubeUrl = youtubeUrl.trim(),
                        updatedAt = System.currentTimeMillis()
                    )
                    if (onSaveWithResult != null) {
                        isSavingSettings = true
                        onSaveWithResult(candidateSettings) { success, msg ->
                            isSavingSettings = false
                            if (success) {
                                qrUrl = cleanUploaded
                                qrStatusMessage = "QR code uploaded & saved to database."
                                qrStatusIsError = false
                            } else {
                                qrUrl = previousQrUrl
                                qrStatusMessage = msg.ifBlank { "Failed to save QR code URL to wallet_settings." }
                                qrStatusIsError = true
                            }
                        }
                    } else {
                        qrUrl = cleanUploaded
                        onSave(candidateSettings)
                        qrStatusMessage = "QR code uploaded & saved."
                        qrStatusIsError = false
                    }
                } else {
                    qrUrl = previousQrUrl
                    qrStatusMessage = "QR image upload failed. Previous QR code preserved."
                    qrStatusIsError = true
                }
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = if (appColors.isDark) appColors.cardElevated else AdminCardBackground),
        border = BorderStroke(1.dp, if (appColors.isDark) appColors.border else AdminBorderDivider),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = null,
                        tint = RevoraPrimaryBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column {
                        Text(
                            text = "ADMIN: MANUAL UPI & ECONOMY SETTINGS",
                            fontWeight = FontWeight.Black,
                            color = if (appColors.isDark) Color.White else AdminPrimaryTextColor,
                            fontSize = 12.sp,
                            letterSpacing = 0.5.sp
                        )
                        Text(
                            text = "Configures UPI ID, Payee name, QR, & limits for all players",
                            color = if (appColors.isDark) TextSecondary else AdminSecondaryTextColor,
                            fontSize = 10.sp
                        )
                    }
                }

                OutlinedButton(
                    onClick = { isExpanded = !isExpanded },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, if (isExpanded) RevoraPrimaryBlue else (if (appColors.isDark) OutlineBorder else AdminBorderDivider)),
                    modifier = Modifier.testTag("btn_toggle_admin_settings")
                ) {
                    Text(
                        text = if (isExpanded) "COLLAPSE" else "CONFIGURE",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isExpanded) RevoraPrimaryBlue else (if (appColors.isDark) TextSecondary else AdminSecondaryTextColor)
                    )
                }
            }

            // Summary row when collapsed
            if (!isExpanded) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (appColors.isDark) CardElevated else AdminPureWhite)
                        .border(1.dp, if (appColors.isDark) appColors.border else AdminBorderDivider, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(text = "Admin UPI ID", color = if (appColors.isDark) TextSecondary else AdminSecondaryTextColor, fontSize = 10.sp)
                        Text(
                            text = if (settings.adminUpiId.isNotBlank()) settings.adminUpiId else "NOT CONFIGURED",
                            color = if (settings.adminUpiId.isNotBlank()) RevoraPrimaryBlue else CrimsonRed,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                    Column {
                        Text(text = "Payee Name", color = TextSecondary, fontSize = 10.sp)
                        Text(text = settings.adminPayeeName, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(text = "Rate", color = TextSecondary, fontSize = 10.sp)
                        Text(text = "₹1 = ${settings.conversionRate} AC", color = NeonGreen, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            // Expanded form
            if (isExpanded) {
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = upiId,
                    onValueChange = { upiId = it },
                    label = { Text("Admin UPI ID (e.g. revora.esports@icici)") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_admin_upi_id"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RevoraPrimaryBlue,
                        unfocusedBorderColor = if (appColors.isDark) OutlineBorder else AdminBorderDivider,
                        focusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor,
                        unfocusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor
                    ),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = payeeName,
                    onValueChange = { payeeName = it },
                    label = { Text("Official Payee Name (e.g. Revora Esports Official)") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_admin_payee_name"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RevoraPrimaryBlue,
                        unfocusedBorderColor = if (appColors.isDark) OutlineBorder else AdminBorderDivider,
                        focusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor,
                        unfocusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor
                    ),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = qrUrl,
                    onValueChange = { qrUrl = it },
                    label = { Text("Admin UPI QR Code Image URL / Link (Optional)") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_admin_qr_url"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RevoraPrimaryBlue,
                        unfocusedBorderColor = if (appColors.isDark) OutlineBorder else AdminBorderDivider,
                        focusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor,
                        unfocusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor
                    ),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            qrPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isUploadingQr,
                        border = BorderStroke(1.dp, RevoraPrimaryBlue),
                        modifier = Modifier.testTag("btn_upload_admin_qr")
                    ) {
                        if (isUploadingQr) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), color = RevoraPrimaryBlue, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("UPLOADING QR...", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = RevoraPrimaryBlue)
                        } else {
                            Icon(Icons.Default.QrCode, contentDescription = null, tint = RevoraPrimaryBlue, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("PICK & UPLOAD QR IMAGE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = RevoraPrimaryBlue)
                        }
                    }

                    val normalizedPreviewQr = com.example.data.remote.SupabaseConfig
                        .normalizeStoragePublicUrl(qrUrl)
                        .ifBlank { qrUrl.trim() }
                    if (normalizedPreviewQr.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White)
                                .border(1.dp, RevoraPrimaryBlue, RoundedCornerShape(8.dp))
                                .padding(4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = normalizedPreviewQr,
                                contentDescription = "Admin QR Preview",
                                modifier = Modifier.fillMaxWidth(),
                                contentScale = ContentScale.Fit
                            )
                        }
                    }
                }

                qrStatusMessage?.let { statusMsg ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = statusMsg,
                        color = if (qrStatusIsError) CrimsonRed else NeonGreen,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("txt_admin_qr_status")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = conversionRateText,
                        onValueChange = { if (it.all { c -> c.isDigit() }) conversionRateText = it },
                        label = { Text("Coins / ₹1") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_conversion_rate"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RevoraPrimaryBlue,
                            unfocusedBorderColor = if (appColors.isDark) OutlineBorder else AdminBorderDivider,
                            focusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor,
                            unfocusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor
                        ),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = minDepositText,
                        onValueChange = { if (it.all { c -> c.isDigit() }) minDepositText = it },
                        label = { Text("Min Dep (₹)") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_min_deposit"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RevoraPrimaryBlue,
                            unfocusedBorderColor = if (appColors.isDark) OutlineBorder else AdminBorderDivider,
                            focusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor,
                            unfocusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor
                        ),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = maxDepositText,
                        onValueChange = { if (it.all { c -> c.isDigit() }) maxDepositText = it },
                        label = { Text("Max Dep (₹)") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_max_deposit"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RevoraPrimaryBlue,
                            unfocusedBorderColor = if (appColors.isDark) OutlineBorder else AdminBorderDivider,
                            focusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor,
                            unfocusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor
                        ),
                        singleLine = true
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = minWithdrawalText,
                        onValueChange = { if (it.all { c -> c.isDigit() }) minWithdrawalText = it },
                        label = { Text("Min Wth (AC)") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_min_withdrawal"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RevoraPrimaryBlue,
                            unfocusedBorderColor = if (appColors.isDark) OutlineBorder else AdminBorderDivider,
                            focusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor,
                            unfocusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor
                        ),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = maxWithdrawalText,
                        onValueChange = { if (it.all { c -> c.isDigit() }) maxWithdrawalText = it },
                        label = { Text("Max Wth (AC)") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_max_withdrawal"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RevoraPrimaryBlue,
                            unfocusedBorderColor = if (appColors.isDark) OutlineBorder else AdminBorderDivider,
                            focusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor,
                            unfocusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor
                        ),
                        singleLine = true
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "CONTACT US & OFFICIAL SOCIAL CHANNELS (OPTIONAL)",
                    fontWeight = FontWeight.Black,
                    color = RevoraPrimaryBlue,
                    fontSize = 11.sp
                )
                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = supportEmail,
                    onValueChange = { supportEmail = it },
                    label = { Text("Support Email (e.g. support@revora.gg)") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_admin_support_email"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RevoraPrimaryBlue,
                        unfocusedBorderColor = if (appColors.isDark) OutlineBorder else AdminBorderDivider,
                        focusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor,
                        unfocusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor
                    ),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = whatsappUrl,
                    onValueChange = { whatsappUrl = it },
                    label = { Text("WhatsApp Channel / Support Link (https://...)") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_admin_whatsapp_url"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RevoraPrimaryBlue,
                        unfocusedBorderColor = if (appColors.isDark) OutlineBorder else AdminBorderDivider,
                        focusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor,
                        unfocusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor
                    ),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = telegramUrl,
                    onValueChange = { telegramUrl = it },
                    label = { Text("Telegram Channel Link (https://t.me/...)") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_admin_telegram_url"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RevoraPrimaryBlue,
                        unfocusedBorderColor = if (appColors.isDark) OutlineBorder else AdminBorderDivider,
                        focusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor,
                        unfocusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor
                    ),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = instagramUrl,
                    onValueChange = { instagramUrl = it },
                    label = { Text("Instagram Link (https://instagram.com/...)") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_admin_instagram_url"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RevoraPrimaryBlue,
                        unfocusedBorderColor = if (appColors.isDark) OutlineBorder else AdminBorderDivider,
                        focusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor,
                        unfocusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor
                    ),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = youtubeUrl,
                    onValueChange = { youtubeUrl = it },
                    label = { Text("YouTube Channel Link (https://youtube.com/...)") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_admin_youtube_url"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RevoraPrimaryBlue,
                        unfocusedBorderColor = if (appColors.isDark) OutlineBorder else AdminBorderDivider,
                        focusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor,
                        unfocusedTextColor = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor
                    ),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Enable Player Deposits", color = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Switch(
                        checked = isDepositEnabled,
                        onCheckedChange = { isDepositEnabled = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = RevoraPrimaryBlue)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Enable Player Withdrawals", color = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Switch(
                        checked = isWithdrawalEnabled,
                        onCheckedChange = { isWithdrawalEnabled = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = RevoraPrimaryBlue)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = {
                        val rate = conversionRateText.toIntOrNull() ?: 1
                        val minDep = minDepositText.toIntOrNull() ?: 10
                        val maxDep = maxDepositText.toIntOrNull() ?: 5000
                        val minWth = minWithdrawalText.toIntOrNull() ?: 10
                        val maxWth = maxWithdrawalText.toIntOrNull() ?: 10000

                        val updated = settings.copy(
                            adminPayeeName = payeeName.trim(),
                            adminUpiId = upiId.trim(),
                            adminUpiQrUrl = qrUrl.trim(),
                            conversionRate = rate,
                            minDepositInr = minDep,
                            maxDepositInr = maxDep,
                            minWithdrawalAc = minWth,
                            maxWithdrawalAc = maxWth,
                            isDepositEnabled = isDepositEnabled,
                            isWithdrawalEnabled = isWithdrawalEnabled,
                            supportEmail = supportEmail.trim(),
                            whatsappUrl = whatsappUrl.trim(),
                            telegramUrl = telegramUrl.trim(),
                            instagramUrl = instagramUrl.trim(),
                            youtubeUrl = youtubeUrl.trim(),
                            updatedAt = System.currentTimeMillis()
                        )
                        if (onSaveWithResult != null) {
                            isSavingSettings = true
                            onSaveWithResult(updated) { success, msg ->
                                isSavingSettings = false
                                if (success) {
                                    qrStatusMessage = null
                                    qrStatusIsError = false
                                    isExpanded = false
                                } else {
                                    qrStatusMessage = msg
                                    qrStatusIsError = true
                                }
                            }
                        } else {
                            onSave(updated)
                            isExpanded = false
                        }
                    },
                    enabled = !isUploadingQr && !isSavingSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("btn_save_payment_settings"),
                    colors = ButtonDefaults.buttonColors(containerColor = RevoraPrimaryBlue)
                ) {
                    Text(
                        if (isUploadingQr) "UPLOADING QR IMAGE..." else "SAVE PAYMENT CONFIGURATION",
                        fontWeight = FontWeight.Black,
                        color = Color.White
                    )
                }
            }
        }
    }
}

/**
 * Admin Card for reviewing and approving/rejecting manual UPI deposit requests.
 */
@Composable
fun AdminDepositRequestCard(
    deposit: WalletDepositEntity,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    val appColors = com.example.ui.theme.LocalAppColors.current
    val dateStr = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(deposit.createdAt))

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = if (appColors.isDark) appColors.cardElevated else AdminCardBackground),
        border = BorderStroke(
            1.dp,
            when (deposit.status) {
                "APPROVED" -> StatusSuccess.copy(alpha = 0.5f)
                "REJECTED" -> StatusError.copy(alpha = 0.5f)
                else -> if (appColors.isDark) appColors.border else AdminBorderDivider
            }
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header Row: Badge & Status & Date
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(
                                when (deposit.status) {
                                    "APPROVED" -> StatusSuccess.copy(alpha = 0.15f)
                                    "REJECTED" -> StatusError.copy(alpha = 0.15f)
                                    else -> RevoraPrimaryBlue.copy(alpha = 0.15f)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Payment,
                            contentDescription = null,
                            tint = when (deposit.status) {
                                "APPROVED" -> StatusSuccess
                                "REJECTED" -> StatusError
                                else -> RevoraPrimaryBlue
                            },
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "DEPOSIT #${deposit.id.takeLast(8).uppercase()}",
                            fontWeight = FontWeight.Black,
                            color = if (appColors.isDark) appColors.textPrimary else AdminPrimaryTextColor,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                        Text(
                            text = dateStr,
                            color = if (appColors.isDark) appColors.textTertiary else AdminSecondaryTextColor,
                            fontSize = 10.sp
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            when (deposit.status) {
                                "APPROVED" -> StatusSuccess.copy(alpha = 0.15f)
                                "REJECTED" -> StatusError.copy(alpha = 0.15f)
                                else -> StatusWarning.copy(alpha = 0.15f)
                            }
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = deposit.status,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        color = when (deposit.status) {
                            "APPROVED" -> StatusSuccess
                            "REJECTED" -> StatusError
                            else -> StatusWarning
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Main Info: Left User Details vs Right Amount
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = deposit.userIgn.ifBlank { deposit.userFullName.ifBlank { "Player" } },
                        fontWeight = FontWeight.Bold,
                        color = if (appColors.isDark) appColors.textPrimary else AdminPrimaryTextColor,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "User ID: ${deposit.userId}",
                        color = if (appColors.isDark) appColors.textSecondary else AdminSecondaryTextColor,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "₹${deposit.amountInrPaise / 100}",
                        fontWeight = FontWeight.Black,
                        color = if (appColors.isDark) appColors.textPrimary else AdminPrimaryTextColor,
                        fontSize = 18.sp
                    )
                    Text(
                        text = "+${deposit.coinAmount} AC",
                        fontWeight = FontWeight.Bold,
                        color = StatusSuccess,
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // UTR & Reference Block
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (appColors.isDark) appColors.surface else AdminPureWhite)
                    .border(1.dp, if (appColors.isDark) appColors.border else AdminBorderDivider, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "UTR: ${deposit.utrNumber.ifBlank { "N/A" }}",
                        color = if (appColors.isDark) appColors.textPrimary else AdminPrimaryTextColor,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (deposit.payerUpiId.isNotBlank()) {
                        Text(
                            text = "UPI: ${deposit.payerUpiId}",
                            color = if (appColors.isDark) appColors.textSecondary else AdminSecondaryTextColor,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (deposit.utrNumber.isNotBlank()) {
                    OutlinedButton(
                        onClick = { clipboardManager.setText(AnnotatedString(deposit.utrNumber)) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, if (appColors.isDark) appColors.border else AdminBorderDivider)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = if (appColors.isDark) appColors.textSecondary else AdminSecondaryTextColor, modifier = Modifier.size(11.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("COPY", fontSize = 9.sp, color = if (appColors.isDark) appColors.textSecondary else AdminSecondaryTextColor, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Payment Screenshot Proof Preview (if attached by player)
            if (!deposit.screenshotUri.isNullOrBlank()) {
                var showFullScreenshot by remember { mutableStateOf(false) }
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (appColors.isDark) CardElevated else AdminCardBackground)
                        .border(1.dp, if (appColors.isDark) appColors.border else AdminBorderDivider, RoundedCornerShape(8.dp))
                        .clickable { showFullScreenshot = true }
                        .padding(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "PAYMENT SCREENSHOT PROOF (TAP TO ENLARGE)",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = RevoraPrimaryBlue
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    AsyncImage(
                        model = deposit.screenshotUri,
                        contentDescription = "Player Payment Screenshot",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .clip(RoundedCornerShape(6.dp)),
                        contentScale = ContentScale.Crop
                    )
                }

                if (showFullScreenshot) {
                    Dialog(onDismissRequest = { showFullScreenshot = false }) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth(0.96f)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, if (appColors.isDark) appColors.border else AdminBorderDivider, RoundedCornerShape(14.dp)),
                            color = if (appColors.isDark) SurfaceDark else AdminPureWhite
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "UTR: ${deposit.utrNumber} • ₹${deposit.amountInrPaise / 100}",
                                        fontWeight = FontWeight.Black,
                                        color = if (appColors.isDark) TextPrimary else AdminPrimaryTextColor,
                                        fontSize = 13.sp
                                    )
                                    IconButton(onClick = { showFullScreenshot = false }) {
                                        Icon(Icons.Default.Close, contentDescription = "Close", tint = if (appColors.isDark) TextSecondary else AdminSecondaryTextColor)
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                AsyncImage(
                                    model = deposit.screenshotUri,
                                    contentDescription = "Full Payment Screenshot",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(360.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                    contentScale = ContentScale.Fit
                                )
                            }
                        }
                    }
                }
            }

            // Status Details & Action Buttons
            if (deposit.status == "PENDING") {
                var isApproving by remember { mutableStateOf(false) }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onReject,
                        enabled = !isApproving,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("btn_reject_deposit_${deposit.id}"),
                        border = BorderStroke(1.dp, StatusError),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusError)
                    ) {
                        Text("REJECT", fontWeight = FontWeight.Bold, color = StatusError, fontSize = 12.sp, maxLines = 1)
                    }

                    Button(
                        onClick = {
                            if (!isApproving) {
                                isApproving = true
                                onApprove()
                            }
                        },
                        enabled = !isApproving,
                        modifier = Modifier
                            .weight(1.6f)
                            .height(48.dp)
                            .testTag("btn_approve_deposit_${deposit.id}"),
                        colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        if (isApproving) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("APPROVING...", fontWeight = FontWeight.Black, color = Color.White, fontSize = 12.sp)
                        } else {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("APPROVE & CREDIT", fontWeight = FontWeight.Black, color = Color.White, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            } else if (deposit.status == "REJECTED") {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Reason: ${deposit.rejectionReason ?: "Payment verification failed"}",
                    color = StatusError,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            } else if (deposit.status == "APPROVED") {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Approved by Admin • Coins credited exactly once to player wallet.",
                    color = StatusSuccess,
                    fontSize = 10.sp
                )
            }
        }
    }
}

/**
 * Admin Card for reviewing and managing manual withdrawal requests.
 */
@Composable
fun AdminWithdrawalRequestCard(
    withdrawal: WalletWithdrawalEntity,
    onMarkProcessing: () -> Unit = {},
    onCompletePayout: () -> Unit,
    onReject: () -> Unit,
    isProcessingAction: Boolean = false,
    onMarkProcessingWithResult: (((Boolean, String) -> Unit) -> Unit)? = null
) {
    val clipboardManager = LocalClipboardManager.current
    val appColors = com.example.ui.theme.LocalAppColors.current
    val dateStr = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(withdrawal.createdAt))
    var isLocalBusy by remember(withdrawal.id, withdrawal.status, isProcessingAction) { mutableStateOf(false) }
    var actionFeedbackMessage by remember(withdrawal.id, withdrawal.status) { mutableStateOf<String?>(null) }
    var actionFeedbackIsError by remember(withdrawal.id, withdrawal.status) { mutableStateOf(false) }
    val isBusy = isProcessingAction || isLocalBusy

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = if (appColors.isDark) appColors.cardElevated else AdminCardBackground),
        border = BorderStroke(
            1.dp,
            when (withdrawal.status) {
                "COMPLETED" -> StatusSuccess.copy(alpha = 0.5f)
                "PROCESSING" -> RevoraPrimaryBlue.copy(alpha = 0.5f)
                "REJECTED" -> StatusError.copy(alpha = 0.5f)
                else -> if (appColors.isDark) appColors.border else AdminBorderDivider
            }
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header Row: Request ID & Status
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(
                                when (withdrawal.status) {
                                    "COMPLETED" -> StatusSuccess.copy(alpha = 0.15f)
                                    "PROCESSING" -> RevoraPrimaryBlue.copy(alpha = 0.15f)
                                    "REJECTED" -> StatusError.copy(alpha = 0.15f)
                                    else -> StatusWarning.copy(alpha = 0.15f)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountBalanceWallet,
                            contentDescription = null,
                            tint = when (withdrawal.status) {
                                "COMPLETED" -> StatusSuccess
                                "PROCESSING" -> RevoraPrimaryBlue
                                "REJECTED" -> StatusError
                                else -> StatusWarning
                            },
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "WITHDRAWAL #${withdrawal.id.takeLast(8).uppercase()}",
                            fontWeight = FontWeight.Black,
                            color = if (appColors.isDark) appColors.textPrimary else AdminPrimaryTextColor,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                        Text(
                            text = dateStr,
                            color = if (appColors.isDark) appColors.textTertiary else AdminSecondaryTextColor,
                            fontSize = 10.sp
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            when (withdrawal.status) {
                                "COMPLETED" -> StatusSuccess.copy(alpha = 0.15f)
                                "PROCESSING" -> RevoraPrimaryBlue.copy(alpha = 0.15f)
                                "REJECTED" -> StatusError.copy(alpha = 0.15f)
                                else -> StatusWarning.copy(alpha = 0.15f)
                            }
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = withdrawal.status,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        color = when (withdrawal.status) {
                            "COMPLETED" -> StatusSuccess
                            "PROCESSING" -> RevoraPrimaryBlue
                            "REJECTED" -> StatusError
                            else -> StatusWarning
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Player info & Amount
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = withdrawal.userIgn.ifBlank { "Player" },
                        fontWeight = FontWeight.Bold,
                        color = if (appColors.isDark) appColors.textPrimary else AdminPrimaryTextColor,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "User ID: ${withdrawal.userId}",
                        color = if (appColors.isDark) appColors.textSecondary else AdminSecondaryTextColor,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "₹${withdrawal.amountInr.toInt()}",
                        fontWeight = FontWeight.Black,
                        color = if (appColors.isDark) appColors.textPrimary else AdminPrimaryTextColor,
                        fontSize = 18.sp
                    )
                    Text(
                        text = "${withdrawal.coinAmount} AC",
                        fontWeight = FontWeight.Bold,
                        color = RevoraPrimaryBlue,
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Receiving UPI Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (appColors.isDark) appColors.surface else AdminPureWhite)
                    .border(1.dp, if (appColors.isDark) appColors.border else AdminBorderDivider, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Receiving UPI ID", color = if (appColors.isDark) appColors.textSecondary else AdminSecondaryTextColor, fontSize = 10.sp)
                    Text(
                        text = withdrawal.receivingUpiId,
                        fontWeight = FontWeight.Bold,
                        color = if (appColors.isDark) Color.White else AdminPrimaryTextColor,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = { clipboardManager.setText(AnnotatedString(withdrawal.receivingUpiId)) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, RevoraPrimaryBlue.copy(alpha = 0.5f))
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, tint = RevoraPrimaryBlue, modifier = Modifier.size(11.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("COPY UPI", fontSize = 9.sp, color = RevoraPrimaryBlue, fontWeight = FontWeight.Bold)
                }
            }

            // Action Buttons
            when (withdrawal.status) {
                "PENDING" -> {
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (!isBusy) {
                                        onReject()
                                    }
                                },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("btn_reject_withdrawal_${withdrawal.id}"),
                                colors = ButtonDefaults.buttonColors(containerColor = StatusError.copy(alpha = 0.15f)),
                                border = BorderStroke(1.dp, StatusError),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("REJECT", fontWeight = FontWeight.Bold, color = StatusError, fontSize = 11.sp)
                            }

                            Button(
                                onClick = {
                                    if (!isBusy) {
                                        isLocalBusy = true
                                        actionFeedbackMessage = null
                                        if (onMarkProcessingWithResult != null) {
                                            onMarkProcessingWithResult { success, msg ->
                                                isLocalBusy = false
                                                actionFeedbackMessage = msg
                                                actionFeedbackIsError = !success
                                            }
                                        } else {
                                            onMarkProcessing()
                                        }
                                    }
                                },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .weight(1.3f)
                                    .height(48.dp)
                                    .testTag("btn_process_withdrawal_${withdrawal.id}"),
                                colors = ButtonDefaults.buttonColors(containerColor = RevoraPrimaryBlue),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = Color.White,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        "UPDATING...",
                                        fontWeight = FontWeight.Black,
                                        color = Color.White,
                                        fontSize = 11.sp
                                    )
                                } else {
                                    Icon(Icons.Default.HourglassTop, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        "MARK PROCESSING",
                                        fontWeight = FontWeight.Black,
                                        color = Color.White,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                if (!isBusy) {
                                    onCompletePayout()
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("btn_complete_payout_${withdrawal.id}"),
                            colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("CONFIRM PAYOUT SENT (ENTER UTR)", fontWeight = FontWeight.Black, color = Color.White, fontSize = 11.sp)
                        }
                    }
                }
                "PROCESSING" -> {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                if (!isBusy) {
                                    onReject()
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("btn_reject_withdrawal_${withdrawal.id}"),
                            colors = ButtonDefaults.buttonColors(containerColor = StatusError.copy(alpha = 0.15f)),
                            border = BorderStroke(1.dp, StatusError),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("REJECT", fontWeight = FontWeight.Bold, color = StatusError, fontSize = 11.sp)
                        }

                        Button(
                            onClick = {
                                if (!isBusy) {
                                    onCompletePayout()
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1.5f)
                                .height(48.dp)
                                .testTag("btn_complete_payout_${withdrawal.id}"),
                            colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("COMPLETE PAYOUT", fontWeight = FontWeight.Black, color = Color.White, fontSize = 11.sp)
                        }
                    }
                }
                "COMPLETED" -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Completed: ${withdrawal.payoutReference?.takeIf { it.isNotBlank() }?.let { "UTR $it" } ?: "Payout Dispatched"}",
                        color = StatusSuccess,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                "REJECTED" -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Rejected & Refunded: ${withdrawal.rejectionReason ?: "Request rejected"} • Reserved coins released back to user.",
                        color = StatusError,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            actionFeedbackMessage?.takeIf { it.isNotBlank() }?.let { msg ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = msg,
                    color = if (actionFeedbackIsError) StatusError else StatusSuccess,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.testTag("txt_withdrawal_feedback_${withdrawal.id}")
                )
            }
        }
    }
}

/**
 * Dialog for admin to input rejection reason for a deposit.
 */
@Composable
fun RejectDepositDialog(
    deposit: WalletDepositEntity,
    onDismiss: () -> Unit,
    onConfirm: (reason: String) -> Unit
) {
    var reason by remember { mutableStateOf("Invalid UTR / Payment not received in bank account") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, OutlineBorder, RoundedCornerShape(14.dp)),
            color = SurfaceDark
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "REJECT DEPOSIT REQUEST",
                    fontWeight = FontWeight.Black,
                    color = StatusError,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Deposit ${deposit.id} for ₹${deposit.amountInrPaise / 100} by ${deposit.userIgn}. Coins will not be credited.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Rejection Reason") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_deposit_reject_reason"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StatusError,
                        unfocusedBorderColor = OutlineBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = CardElevated)
                    ) {
                        Text("CANCEL", color = TextSecondary)
                    }

                Button(
                    onClick = {
                        if (reason.trim().isNotBlank()) {
                            onConfirm(reason.trim())
                        }
                    },
                    enabled = reason.trim().isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_confirm_reject_deposit"),
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError)
                ) {
                    Text("REJECT DEPOSIT", fontWeight = FontWeight.Bold, color = VoidBlack)
                }
                }
            }
        }
    }
}

/**
 * Dialog for admin to input the Payout Reference / UTR to complete withdrawal.
 */
@Composable
fun CompletePayoutDialog(
    withdrawal: WalletWithdrawalEntity,
    onDismiss: () -> Unit,
    onConfirm: (payoutUtr: String) -> Unit = {},
    onConfirmWithResult: ((payoutUtr: String, onDone: (Boolean, String) -> Unit) -> Unit)? = null
) {
    var payoutUtr by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = { if (!isSubmitting) onDismiss() }) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, OutlineBorder, RoundedCornerShape(14.dp)),
            color = SurfaceDark
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "RECORD PAYOUT COMPLETION",
                    fontWeight = FontWeight.Black,
                    color = StatusSuccess,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Transfer ₹${withdrawal.amountInr.toInt()} to ${withdrawal.receivingUpiId} outside app, then enter the banking UTR reference below.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = payoutUtr,
                    onValueChange = {
                        payoutUtr = it
                        errorMessage = ""
                    },
                    label = { Text("Payout Bank UTR / Reference No. *") },
                    enabled = !isSubmitting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_payout_utr"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StatusSuccess,
                        unfocusedBorderColor = OutlineBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    singleLine = true
                )

                if (errorMessage.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = errorMessage,
                        color = CrimsonRed,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("txt_complete_payout_error")
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = CardElevated)
                    ) {
                        Text("CANCEL", color = TextSecondary)
                    }

                    Button(
                        onClick = {
                            val cleanUtr = payoutUtr.trim()
                            if (cleanUtr.length < 4) {
                                errorMessage = "Please enter a valid payout UTR / bank reference number (at least 4 characters)."
                                return@Button
                            }
                            if (!isSubmitting) {
                                isSubmitting = true
                                errorMessage = ""
                                if (onConfirmWithResult != null) {
                                    onConfirmWithResult(cleanUtr) { success, msg ->
                                        isSubmitting = false
                                        if (!success) {
                                            errorMessage = msg.ifBlank { "Failed to complete withdrawal on server." }
                                        }
                                    }
                                } else {
                                    onConfirm(cleanUtr)
                                }
                            }
                        },
                        enabled = !isSubmitting && payoutUtr.trim().isNotBlank(),
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("btn_confirm_complete_payout"),
                        colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess)
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = VoidBlack, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("COMPLETING...", fontWeight = FontWeight.Bold, color = VoidBlack, fontSize = 11.sp)
                        } else {
                            Text("COMPLETE PAYOUT", fontWeight = FontWeight.Bold, color = VoidBlack, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dialog for admin to reject a withdrawal and return reserved funds to the player.
 */
@Composable
fun RejectWithdrawalDialog(
    withdrawal: WalletWithdrawalEntity,
    onDismiss: () -> Unit,
    onConfirm: (reason: String) -> Unit = {},
    onConfirmWithResult: ((reason: String, onDone: (Boolean, String) -> Unit) -> Unit)? = null
) {
    var reason by remember { mutableStateOf("Invalid UPI address / KYC verification needed") }
    var errorMessage by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = { if (!isSubmitting) onDismiss() }) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, OutlineBorder, RoundedCornerShape(14.dp)),
            color = SurfaceDark
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "REJECT WITHDRAWAL REQUEST",
                    fontWeight = FontWeight.Black,
                    color = StatusError,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Withdrawal of ${withdrawal.coinAmount} AC will be cancelled and the reserved coins will be refunded immediately back to player wallet.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = reason,
                    onValueChange = {
                        reason = it
                        errorMessage = ""
                    },
                    label = { Text("Rejection Reason *") },
                    enabled = !isSubmitting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_withdrawal_reject_reason"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StatusError,
                        unfocusedBorderColor = OutlineBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )

                if (errorMessage.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = errorMessage,
                        color = CrimsonRed,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("txt_reject_withdrawal_error")
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = CardElevated)
                    ) {
                        Text("CANCEL", color = TextSecondary)
                    }

                    Button(
                        onClick = {
                            val cleanReason = reason.trim()
                            if (cleanReason.isBlank()) {
                                errorMessage = "Please enter a rejection reason before rejecting this withdrawal."
                                return@Button
                            }
                            if (!isSubmitting) {
                                isSubmitting = true
                                errorMessage = ""
                                if (onConfirmWithResult != null) {
                                    onConfirmWithResult(cleanReason) { success, msg ->
                                        isSubmitting = false
                                        if (!success) {
                                            errorMessage = msg.ifBlank { "Failed to reject withdrawal on server." }
                                        }
                                    }
                                } else {
                                    onConfirm(cleanReason)
                                }
                            }
                        },
                        enabled = !isSubmitting && reason.trim().isNotBlank(),
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("btn_confirm_reject_withdrawal"),
                        colors = ButtonDefaults.buttonColors(containerColor = StatusError)
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = VoidBlack, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("REJECTING...", fontWeight = FontWeight.Bold, color = VoidBlack, fontSize = 11.sp)
                        } else {
                            Text("REFUND & REJECT", fontWeight = FontWeight.Bold, color = VoidBlack, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Admin Card to upload, edit, enable/disable, reorder, and configure destinations
 * (Tournament, WhatsApp, Telegram, YouTube, HTTPS) for Home Screen Promotional Banners.
 */
@Composable
fun AdminHomeBannersCard(
    banners: List<com.example.data.local.HomeBannerEntity>,
    tournaments: List<com.example.data.local.TournamentEntity>,
    onUploadBannerImage: (android.content.Context, Uri, (String) -> Unit) -> Unit,
    onCreateBanner: (
        imageUrl: String,
        title: String,
        subtitle: String,
        prizePoolAc: Int,
        entryFeeAc: Int,
        targetTournamentId: String,
        displayOrder: Int,
        isActive: Boolean
    ) -> Unit,
    onUpdateBanner: (com.example.data.local.HomeBannerEntity) -> Unit,
    onDeleteBanner: (String) -> Unit
) {
    val context = LocalContext.current
    var isAddingOrEditing by remember { mutableStateOf(false) }
    var editingBannerId by remember { mutableStateOf<String?>(null) }
    var isUploadingImage by remember { mutableStateOf(false) }

    var imageUrl by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var subtitle by remember { mutableStateOf("") }
    var prizePoolText by remember { mutableStateOf("0") }
    var entryFeeText by remember { mutableStateOf("0") }
    var displayOrderText by remember { mutableStateOf("1") }
    var isActive by remember { mutableStateOf(true) }
    var destinationType by remember { mutableStateOf("TOURNAMENT") } // NONE, TOURNAMENT, WHATSAPP, TELEGRAM, YOUTUBE, HTTPS
    var destinationValue by remember { mutableStateOf("") }

    fun resetForm() {
        editingBannerId = null
        imageUrl = ""
        title = ""
        subtitle = ""
        prizePoolText = "0"
        entryFeeText = "0"
        displayOrderText = ((banners.maxOfOrNull { it.displayOrder } ?: 0) + 1).toString()
        isActive = true
        destinationType = "TOURNAMENT"
        destinationValue = tournaments.firstOrNull()?.id.orEmpty()
    }

    val bannerPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            isUploadingImage = true
            onUploadBannerImage(context, uri) { uploadedUrl ->
                if (uploadedUrl.isNotBlank()) {
                    imageUrl = uploadedUrl
                }
                isUploadingImage = false
            }
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_admin_home_banners"),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(1.dp, FireOrange.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ADMIN: HOME PROMOTIONAL BANNERS (${banners.size})",
                        fontWeight = FontWeight.Black,
                        color = FireOrange,
                        fontSize = 12.sp,
                        letterSpacing = 0.5.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Upload slides, reorder, toggle visibility, and link to Tournaments, WhatsApp, Telegram, YouTube, or HTTPS",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = {
                    if (isAddingOrEditing) {
                        isAddingOrEditing = false
                    } else {
                        resetForm()
                        isAddingOrEditing = true
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isAddingOrEditing) CardElevated else FireOrange
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .testTag("btn_toggle_banner_editor")
            ) {
                Text(
                    text = if (isAddingOrEditing) "CLOSE BANNER EDITOR" else "+ ADD NEW PROMOTIONAL BANNER",
                    fontWeight = FontWeight.Black,
                    color = if (isAddingOrEditing) TextSecondary else VoidBlack,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }

            if (isAddingOrEditing) {
                Spacer(modifier = Modifier.height(14.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CardElevated),
                    border = BorderStroke(1.dp, OutlineBorder),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = if (editingBannerId != null) "EDIT PROMOTIONAL BANNER" else "CREATE PROMOTIONAL BANNER",
                            fontWeight = FontWeight.Black,
                            color = FlameYellow,
                            fontSize = 12.sp
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // Image Upload & Preview
                        if (imageUrl.isNotBlank()) {
                            AsyncImage(
                                model = imageUrl,
                                contentDescription = "Banner Preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(110.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, OutlineBorder, RoundedCornerShape(8.dp))
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        OutlinedButton(
                            onClick = {
                                bannerPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isUploadingImage,
                            border = BorderStroke(1.dp, FireOrange),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(38.dp)
                                .testTag("btn_pick_home_banner_image")
                        ) {
                            if (isUploadingImage) {
                                CircularProgressIndicator(modifier = Modifier.size(15.dp), color = FireOrange, strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("UPLOADING TO SUPABASE STORAGE...", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = FireOrange)
                            } else {
                                Text(
                                    text = if (imageUrl.isNotBlank()) "CHANGE BANNER IMAGE (DEVICE GALLERY)" else "UPLOAD BANNER IMAGE FROM DEVICE",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = FireOrange,
                                    maxLines = 1
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = imageUrl,
                            onValueChange = { imageUrl = it },
                            label = { Text("Banner Image URL (Uploaded or Direct HTTPS)") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_banner_image_url"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = FireOrange,
                                unfocusedBorderColor = OutlineBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Banner Headline Title *") },
                            placeholder = { Text("e.g. REVORA PRO SCRIMS SEASON 5") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_banner_title"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = FireOrange,
                                unfocusedBorderColor = OutlineBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = subtitle,
                            onValueChange = { subtitle = it },
                            label = { Text("Banner Subtitle") },
                            placeholder = { Text("e.g. Register your squad now or join official WhatsApp group") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_banner_subtitle"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = FireOrange,
                                unfocusedBorderColor = OutlineBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // Prize Pool, Entry Fee & Display Order (2 rows so fields are never cramped)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = prizePoolText,
                                onValueChange = { if (it.all { c -> c.isDigit() }) prizePoolText = it },
                                label = { Text("Prize Pool (AC)") },
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = FlameYellow,
                                    unfocusedBorderColor = OutlineBorder,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary
                                ),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = entryFeeText,
                                onValueChange = { if (it.all { c -> c.isDigit() }) entryFeeText = it },
                                label = { Text("Entry Fee (AC)") },
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = FlameYellow,
                                    unfocusedBorderColor = OutlineBorder,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary
                                ),
                                singleLine = true
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = displayOrderText,
                                onValueChange = { if (it.all { c -> c.isDigit() }) displayOrderText = it },
                                label = { Text("Slide Order (#)") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("input_banner_order"),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = FireOrange,
                                    unfocusedBorderColor = OutlineBorder,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary
                                ),
                                singleLine = true
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = if (isActive) "Active" else "Hidden",
                                    color = if (isActive) NeonGreen else TextSecondary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = isActive,
                                    onCheckedChange = { isActive = it },
                                    colors = SwitchDefaults.colors(checkedThumbColor = VoidBlack, checkedTrackColor = NeonGreen)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Destination Type Configuration
                        Text(
                            text = "TAP DESTINATION TYPE",
                            fontWeight = FontWeight.Black,
                            color = TextSecondary,
                            fontSize = 10.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        val destOptions = listOf(
                            "TOURNAMENT" to "Tournament",
                            "WHATSAPP" to "WhatsApp",
                            "TELEGRAM" to "Telegram",
                            "YOUTUBE" to "YouTube",
                            "HTTPS" to "HTTPS Link",
                            "NONE" to "None"
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(destOptions) { (typeKey, typeLabel) ->
                                val selected = destinationType == typeKey
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        destinationType = typeKey
                                        if (typeKey == "NONE") {
                                            destinationValue = ""
                                        } else if (typeKey == "TOURNAMENT" && destinationValue.startsWith("http", ignoreCase = true)) {
                                            destinationValue = tournaments.firstOrNull()?.id.orEmpty()
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = typeLabel,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Black else FontWeight.Medium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = FireOrange,
                                        selectedLabelColor = VoidBlack,
                                        containerColor = CardDark,
                                        labelColor = TextSecondary
                                    ),
                                    border = BorderStroke(1.dp, if (selected) FireOrange else OutlineBorder),
                                    modifier = Modifier.testTag("chip_banner_dest_${typeKey.lowercase()}")
                                )
                            }
                        }

                        if (destinationType == "TOURNAMENT") {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Select Target Tournament:",
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(tournaments) { tour ->
                                    val isTourSelected = destinationValue == tour.id
                                    FilterChip(
                                        selected = isTourSelected,
                                        onClick = { destinationValue = tour.id },
                                        label = {
                                            Text(
                                                text = tour.name,
                                                fontSize = 10.sp,
                                                maxLines = 1
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = FlameYellow,
                                            selectedLabelColor = VoidBlack,
                                            containerColor = CardDark,
                                            labelColor = TextPrimary
                                        )
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(
                                value = destinationValue,
                                onValueChange = { destinationValue = it },
                                label = { Text("Target Tournament ID") },
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = FireOrange,
                                    unfocusedBorderColor = OutlineBorder,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary
                                ),
                                singleLine = true
                            )
                        } else if (destinationType != "NONE") {
                            Spacer(modifier = Modifier.height(8.dp))
                            val urlLabel = when (destinationType) {
                                "WHATSAPP" -> "WhatsApp Invite / Chat Link (https://chat.whatsapp.com/... or https://wa.me/...)"
                                "TELEGRAM" -> "Telegram Channel / Group Link (https://t.me/...)"
                                "YOUTUBE" -> "YouTube Stream / Video Link (https://youtube.com/... or https://youtu.be/...)"
                                else -> "Destination HTTPS URL (https://...)"
                            }
                            OutlinedTextField(
                                value = destinationValue,
                                onValueChange = { destinationValue = it },
                                label = { Text(urlLabel) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("input_banner_dest_url"),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = FireOrange,
                                    unfocusedBorderColor = OutlineBorder,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary
                                ),
                                singleLine = true
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    resetForm()
                                    isAddingOrEditing = false
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp),
                                border = BorderStroke(1.dp, OutlineBorder)
                            ) {
                                Text("CANCEL", color = TextSecondary, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = {
                                    val cleanImg = com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(imageUrl.trim())
                                    val storagePath = com.example.data.remote.SupabaseConfig.extractStoragePathFromPublicUrl(cleanImg)
                                    val encodedTarget = com.example.data.local.HomeBannerEntity.encodeDestination(
                                        destinationType,
                                        destinationValue
                                    )
                                    val prizeAc = prizePoolText.toIntOrNull() ?: 0
                                    val entryAc = entryFeeText.toIntOrNull() ?: 0
                                    val orderVal = displayOrderText.toIntOrNull() ?: 1
                                    val existingId = editingBannerId
                                    if (existingId != null) {
                                        onUpdateBanner(
                                            com.example.data.local.HomeBannerEntity(
                                                id = existingId,
                                                imageUrl = cleanImg,
                                                storagePath = storagePath,
                                                explicitDestinationType = destinationType,
                                                explicitDestinationValue = destinationValue.trim(),
                                                title = title.trim().ifBlank { "Revora Official Promotion" },
                                                subtitle = subtitle.trim(),
                                                prizePoolAc = prizeAc,
                                                entryFeeAc = entryAc,
                                                targetTournamentId = encodedTarget,
                                                displayOrder = orderVal,
                                                isActive = isActive
                                            )
                                        )
                                    } else {
                                        onCreateBanner(
                                            cleanImg,
                                            title.trim().ifBlank { "Revora Official Promotion" },
                                            subtitle.trim(),
                                            prizeAc,
                                            entryAc,
                                            encodedTarget,
                                            orderVal,
                                            isActive
                                        )
                                    }
                                    resetForm()
                                    isAddingOrEditing = false
                                },
                                enabled = !isUploadingImage &&
                                    com.example.data.remote.SupabaseConfig.isValidRemoteHttpUrl(
                                        com.example.data.remote.SupabaseConfig.normalizeStoragePublicUrl(imageUrl.trim())
                                    ),
                                modifier = Modifier
                                    .weight(1.4f)
                                    .height(42.dp)
                                    .testTag("btn_save_home_banner"),
                                colors = ButtonDefaults.buttonColors(containerColor = FireOrange)
                            ) {
                                Text(
                                    text = if (editingBannerId != null) "UPDATE BANNER" else "PUBLISH BANNER",
                                    fontWeight = FontWeight.Black,
                                    color = VoidBlack,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }

            // Existing Banners List
            if (banners.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    banners.sortedBy { it.displayOrder }.forEach { banner ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = CardElevated),
                            border = BorderStroke(
                                1.dp,
                                if (banner.isActive) FireOrange.copy(alpha = 0.4f) else OutlineBorder
                            ),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                // Row 1: Order Badge + Title + Active Switch
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(FireOrange.copy(alpha = 0.2f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "#${banner.displayOrder}",
                                                fontWeight = FontWeight.Black,
                                                color = FireOrange,
                                                fontSize = 10.sp
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = banner.title.ifBlank { "Untitled Banner" },
                                                fontWeight = FontWeight.Bold,
                                                color = TextPrimary,
                                                fontSize = 13.sp,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = "Dest: ${banner.destinationType} ${if (banner.destinationValue.isNotBlank()) "• ${banner.destinationValue}" else ""}",
                                                color = TextSecondary,
                                                fontSize = 10.sp,
                                                maxLines = 1
                                            )
                                        }
                                    }

                                    Switch(
                                        checked = banner.isActive,
                                        onCheckedChange = { checked ->
                                            onUpdateBanner(banner.copy(isActive = checked))
                                        },
                                        colors = SwitchDefaults.colors(checkedThumbColor = VoidBlack, checkedTrackColor = NeonGreen)
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                // Row 2: Order Up / Order Down / Edit / Delete Controls
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            onUpdateBanner(banner.copy(displayOrder = (banner.displayOrder - 1).coerceAtLeast(1)))
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, OutlineBorder),
                                        modifier = Modifier.weight(1f).height(32.dp)
                                    ) {
                                        Text("ORDER ↑", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1)
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            onUpdateBanner(banner.copy(displayOrder = banner.displayOrder + 1))
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, OutlineBorder),
                                        modifier = Modifier.weight(1f).height(32.dp)
                                    ) {
                                        Text("ORDER ↓", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextPrimary, maxLines = 1)
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            editingBannerId = banner.id
                                            imageUrl = banner.imageUrl
                                            title = banner.title
                                            subtitle = banner.subtitle
                                            prizePoolText = banner.prizePoolAc.toString()
                                            entryFeeText = banner.entryFeeAc.toString()
                                            displayOrderText = banner.displayOrder.toString()
                                            isActive = banner.isActive
                                            destinationType = banner.destinationType
                                            destinationValue = banner.destinationValue
                                            isAddingOrEditing = true
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, ElectricCyan),
                                        modifier = Modifier.weight(1f).height(32.dp)
                                    ) {
                                        Text("EDIT", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ElectricCyan, maxLines = 1)
                                    }

                                    OutlinedButton(
                                        onClick = { onDeleteBanner(banner.id) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, StatusError.copy(alpha = 0.7f)),
                                        modifier = Modifier.weight(1f).height(32.dp)
                                    ) {
                                        Text("DELETE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = StatusError, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dialog for Admin and Organizer to cancel an active tournament with automatic AC refunds.
 */
@Composable
fun CancelTournamentDialog(
    tournament: TournamentEntity,
    onDismiss: () -> Unit,
    onConfirm: (reason: String) -> Unit = {},
    onConfirmWithResult: ((reason: String, onDone: (Boolean, String) -> Unit) -> Unit)? = null
) {
    var reason by remember { mutableStateOf("Match rescheduled / technical issues") }
    var errorMessage by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }
    val entryFeeAc = kotlin.math.round(tournament.entryFee).toInt()

    Dialog(onDismissRequest = { if (!isSubmitting) onDismiss() }) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, StatusError, RoundedCornerShape(16.dp)),
            color = SurfaceDark
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Cancel, contentDescription = null, tint = StatusError, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "CANCEL TOURNAMENT",
                            fontWeight = FontWeight.Black,
                            color = StatusError,
                            fontSize = 14.sp
                        )
                    }
                    if (!isSubmitting) {
                        IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondary)
                        }
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CardElevated),
                    border = BorderStroke(1.dp, OutlineBorder),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = tournament.name,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${tournament.mode} • ${tournament.mapName} • ${tournament.registeredSlots}/${tournament.maxSlots} Slots",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                        if (entryFeeAc > 0) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Entry Fee: $entryFeeAc AC per participant",
                                fontSize = 11.sp,
                                color = BooyahGold,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(StatusError.copy(alpha = 0.12f))
                        .border(1.dp, StatusError.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        text = if (entryFeeAc > 0)
                            "AUTOMATIC REFUND: All registered participants who paid the entry fee will automatically receive a full refund of $entryFeeAc AC directly into their Revora wallet ledger. This action is irreversible."
                        else
                            "NOTICE: This tournament will be marked CANCELLED and registered participants will be notified.",
                        fontSize = 10.sp,
                        color = TextPrimary,
                        lineHeight = 14.sp
                    )
                }

                OutlinedTextField(
                    value = reason,
                    onValueChange = {
                        reason = it
                        errorMessage = ""
                    },
                    label = { Text("Cancellation Reason (Shown to Players) *") },
                    enabled = !isSubmitting,
                    modifier = Modifier.fillMaxWidth().testTag("input_cancel_tournament_reason"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StatusError,
                        unfocusedBorderColor = OutlineBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    maxLines = 3
                )

                if (errorMessage.isNotBlank()) {
                    Text(
                        text = errorMessage,
                        color = CrimsonRed,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("txt_cancel_tournament_error")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, OutlineBorder)
                    ) {
                        Text("KEEP ACTIVE", fontWeight = FontWeight.Bold, color = TextSecondary, fontSize = 11.sp)
                    }

                    Button(
                        onClick = {
                            val cleanReason = reason.trim()
                            if (cleanReason.isBlank()) {
                                errorMessage = "Please provide a reason for cancelling this tournament."
                                return@Button
                            }
                            if (!isSubmitting) {
                                isSubmitting = true
                                errorMessage = ""
                                if (onConfirmWithResult != null) {
                                    onConfirmWithResult(cleanReason) { success, msg ->
                                        isSubmitting = false
                                        if (!success) {
                                            errorMessage = msg.ifBlank { "Tournament cancellation failed on server." }
                                        }
                                    }
                                } else {
                                    onConfirm(cleanReason)
                                }
                            }
                        },
                        enabled = !isSubmitting && reason.trim().isNotBlank(),
                        modifier = Modifier.weight(1.3f).height(44.dp).testTag("btn_confirm_cancel_tournament"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = StatusError)
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = VoidBlack, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("REFUNDING...", fontWeight = FontWeight.Black, color = VoidBlack, fontSize = 11.sp)
                        } else {
                            Text("CONFIRM CANCEL & REFUND", fontWeight = FontWeight.Black, color = VoidBlack, fontSize = 10.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dialog for Admin and Organizer to cancel an individual scheduled match.
 */
@Composable
fun CancelMatchDialog(
    match: TournamentMatchEntity,
    onDismiss: () -> Unit,
    onConfirm: (reason: String) -> Unit
) {
    var reason by remember { mutableStateOf("Match cancelled by organizer") }
    var isSubmitting by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = { if (!isSubmitting) onDismiss() }) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, StatusWarning, RoundedCornerShape(16.dp)),
            color = SurfaceDark
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "CANCEL MATCH #${match.matchNumber}",
                        fontWeight = FontWeight.Black,
                        color = StatusWarning,
                        fontSize = 14.sp
                    )
                    if (!isSubmitting) {
                        IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondary)
                        }
                    }
                }

                Text(
                    text = "${match.name} (${match.mapName}) will be marked as ABANDONED in the schedule.",
                    color = TextSecondary,
                    fontSize = 11.sp
                )

                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Cancellation Note") },
                    enabled = !isSubmitting,
                    modifier = Modifier.fillMaxWidth().testTag("input_cancel_match_reason"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StatusWarning,
                        unfocusedBorderColor = OutlineBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    maxLines = 2
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        modifier = Modifier.weight(1f).height(42.dp),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, OutlineBorder)
                    ) {
                        Text("DISMISS", fontWeight = FontWeight.Bold, color = TextSecondary, fontSize = 11.sp)
                    }

                    Button(
                        onClick = {
                            isSubmitting = true
                            onConfirm(reason)
                        },
                        enabled = !isSubmitting,
                        modifier = Modifier.weight(1.2f).height(42.dp).testTag("btn_confirm_cancel_match"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = StatusWarning)
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = VoidBlack, strokeWidth = 2.dp)
                        } else {
                            Text("CONFIRM CANCEL", fontWeight = FontWeight.Black, color = VoidBlack, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

