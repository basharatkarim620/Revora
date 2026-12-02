package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.SupabaseConfig
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.RevoraIcons
import com.example.util.MissionDto
import com.example.util.PlayerMissionProgressDto
import com.example.util.PlayerRankedProfileDto
import com.example.util.PlayerRpLedgerEntryDto
import com.example.util.PlayerSeasonHistoryDto
import com.example.util.RankTierConfigDto
import com.example.util.RankedSeasonDto
import com.example.util.RevoraRankTier
import com.example.util.RevoraRankedEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Subtle green online dot rendered ONLY when a user is genuinely online.
 * Offline users display no indicator.
 */
@Composable
fun RevoraOnlinePresenceDot(
    isOnline: Boolean,
    sizeDp: Dp = 8.dp,
    modifier: Modifier = Modifier
) {
    if (!isOnline) return
    val appColors = LocalAppColors.current
    Box(
        modifier = modifier
            .size(sizeDp)
            .clip(CircleShape)
            .background(Color(0xFF22C55E))
            .border(1.2.dp, appColors.surfacePrimary, CircleShape)
    )
}

/**
 * Custom original Revora competitive rank emblem rendered with realistic metallic materials:
 * - Bronze: Brushed antique bronze
 * - Silver: Satin polished silver
 * - Gold: Champagne gold
 * - Platinum: Platinum & cool steel
 * - Diamond: Precision-cut crystal & faceted blue-white reflection
 * - Master: Deep purple/violet enamel with platinum trim
 * - Legend: Champagne gold with rose-gold prestige detailing
 */
@Composable
fun RevoraRankBadge(
    tier: RevoraRankTier,
    division: String = "",
    sizeDp: Dp = 36.dp,
    showLabel: Boolean = false,
    modifier: Modifier = Modifier
) {
    val palette = remember(tier) { getRankMaterialPalette(tier) }
    val divLabel = remember(tier, division) {
        if (tier.hasDivisions) division.trim().ifBlank { "I" } else if (tier == RevoraRankTier.LEGEND) "★" else "M"
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier.size(sizeDp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cx = w / 2f
                val cy = h / 2f
                val r = min(w, h) / 2f * 0.90f

                // Outer crest wings for Master & Legend
                if (tier == RevoraRankTier.MASTER || tier == RevoraRankTier.LEGEND) {
                    val wingPath = Path().apply {
                        moveTo(cx - r * 0.98f, cy - r * 0.15f)
                        lineTo(cx - r * 0.65f, cy - r * 0.72f)
                        lineTo(cx, cy - r * 0.98f)
                        lineTo(cx + r * 0.65f, cy - r * 0.72f)
                        lineTo(cx + r * 0.98f, cy - r * 0.15f)
                        lineTo(cx + r * 0.68f, cy + r * 0.62f)
                        lineTo(cx, cy + r * 1.02f)
                        lineTo(cx - r * 0.68f, cy + r * 0.62f)
                        close()
                    }
                    drawPath(
                        path = wingPath,
                        brush = Brush.linearGradient(
                            colors = palette.outerMetallicColors,
                            start = Offset(0f, 0f),
                            end = Offset(w, h)
                        )
                    )
                }

                // Precision hexagonal / shield outer bevel
                val shieldPath = Path().apply {
                    val sides = if (tier == RevoraRankTier.DIAMOND || tier == RevoraRankTier.PLATINUM) 8 else 6
                    for (i in 0 until sides) {
                        val angle = Math.toRadians((i * (360.0 / sides)) - 90.0)
                        val px = cx + (r * 0.88f * cos(angle)).toFloat()
                        val py = cy + (r * 0.88f * sin(angle)).toFloat()
                        if (i == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }

                drawPath(
                    path = shieldPath,
                    brush = Brush.linearGradient(
                        colors = palette.outerMetallicColors,
                        start = Offset(0f, 0f),
                        end = Offset(w, h)
                    )
                )

                // Inner core facet
                val innerPath = Path().apply {
                    val sides = if (tier == RevoraRankTier.DIAMOND || tier == RevoraRankTier.PLATINUM) 8 else 6
                    for (i in 0 until sides) {
                        val angle = Math.toRadians((i * (360.0 / sides)) - 90.0)
                        val px = cx + (r * 0.68f * cos(angle)).toFloat()
                        val py = cy + (r * 0.68f * sin(angle)).toFloat()
                        if (i == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }

                drawPath(
                    path = innerPath,
                    brush = Brush.verticalGradient(
                        colors = palette.coreEnamelColors,
                        startY = cy - r * 0.68f,
                        endY = cy + r * 0.68f
                    )
                )

                // Specular metallic rim stroke
                drawPath(
                    path = innerPath,
                    color = palette.rimHighlight,
                    style = Stroke(
                        width = (w * 0.045f).coerceAtLeast(1.2f),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            Text(
                text = divLabel,
                color = palette.symbolColor,
                fontSize = (sizeDp.value * 0.29f).coerceIn(8f, 16f).sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Serif,
                textAlign = TextAlign.Center
            )
        }

        if (showLabel) {
            val fullText = if (tier.hasDivisions && division.isNotBlank()) {
                "${tier.displayName} $division"
            } else {
                tier.displayName
            }
            Text(
                text = fullText,
                color = palette.labelAccent,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

data class RankMaterialPalette(
    val outerMetallicColors: List<Color>,
    val coreEnamelColors: List<Color>,
    val rimHighlight: Color,
    val symbolColor: Color,
    val labelAccent: Color
)

fun getRankMaterialPalette(tier: RevoraRankTier): RankMaterialPalette {
    return when (tier) {
        RevoraRankTier.BRONZE -> RankMaterialPalette(
            outerMetallicColors = listOf(Color(0xFFE6A868), Color(0xFFCD7F32), Color(0xFF6E4219)),
            coreEnamelColors = listOf(Color(0xFF4A2C11), Color(0xFF2B1808)),
            rimHighlight = Color(0xFFF3C692),
            symbolColor = Color(0xFFF6D5B0),
            labelAccent = Color(0xFFD99048)
        )
        RevoraRankTier.SILVER -> RankMaterialPalette(
            outerMetallicColors = listOf(Color(0xFFF1F5F9), Color(0xFFC0C8D2), Color(0xFF64748B)),
            coreEnamelColors = listOf(Color(0xFF334155), Color(0xFF1E293B)),
            rimHighlight = Color(0xFFFFFFFF),
            symbolColor = Color(0xFFF8FAFC),
            labelAccent = Color(0xFFCBD5E1)
        )
        RevoraRankTier.GOLD -> RankMaterialPalette(
            outerMetallicColors = listOf(Color(0xFFFBF0B9), Color(0xFFD4AF37), Color(0xFF8A640F)),
            coreEnamelColors = listOf(Color(0xFF422D05), Color(0xFF261902)),
            rimHighlight = Color(0xFFFEF08A),
            symbolColor = Color(0xFFFEF9C3),
            labelAccent = Color(0xFFFACC15)
        )
        RevoraRankTier.PLATINUM -> RankMaterialPalette(
            outerMetallicColors = listOf(Color(0xFFE2E8F0), Color(0xFF94A3B8), Color(0xFF475569)),
            coreEnamelColors = listOf(Color(0xFF0F2942), Color(0xFF081726)),
            rimHighlight = Color(0xFF7DD3FC),
            symbolColor = Color(0xFFE0F2FE),
            labelAccent = Color(0xFF7DD3FC)
        )
        RevoraRankTier.DIAMOND -> RankMaterialPalette(
            outerMetallicColors = listOf(Color(0xFFE0F2FE), Color(0xFF38BDF8), Color(0xFF0284C7)),
            coreEnamelColors = listOf(Color(0xFF0C4A6E), Color(0xFF082F49)),
            rimHighlight = Color(0xFFBAE6FD),
            symbolColor = Color(0xFFF0F9FF),
            labelAccent = Color(0xFF38BDF8)
        )
        RevoraRankTier.MASTER -> RankMaterialPalette(
            outerMetallicColors = listOf(Color(0xFFE2E8F0), Color(0xFFA855F7), Color(0xFF4C1D95)),
            coreEnamelColors = listOf(Color(0xFF581C87), Color(0xFF2E1065)),
            rimHighlight = Color(0xFFD8B4FE),
            symbolColor = Color(0xFFF3E8FF),
            labelAccent = Color(0xFFC084FC)
        )
        RevoraRankTier.LEGEND -> RankMaterialPalette(
            outerMetallicColors = listOf(Color(0xFFFDE68A), Color(0xFFF59E0B), Color(0xFFFB7185), Color(0xFFD97706)),
            coreEnamelColors = listOf(Color(0xFF4C0519), Color(0xFF1F1206)),
            rimHighlight = Color(0xFFFECDD3),
            symbolColor = Color(0xFFFEF3C7),
            labelAccent = Color(0xFFFBBF24)
        )
    }
}

/**
 * Renders a player's username with automatic Master or Legend prestige treatment
 * derived strictly from their verified Revora rank.
 */
@Composable
fun RevoraRankedUsernameText(
    username: String,
    userId: String? = null,
    explicitRankTier: RevoraRankTier? = null,
    fontSize: TextUnit = 14.sp,
    fontWeight: FontWeight = FontWeight.Bold,
    defaultColor: Color = Color.Unspecified,
    showMiniBadge: Boolean = false,
    maxLines: Int = 1,
    modifier: Modifier = Modifier
) {
    val appColors = LocalAppColors.current
    val rankedVersion by SupabaseConfig.rankedRegistryVersion.collectAsState()
    val resolvedProfile = remember(userId, rankedVersion) {
        SupabaseConfig.getUserRankedProfile(userId = userId)
    }
    val effectiveTier: RevoraRankTier? = explicitRankTier ?: resolvedProfile?.careerTierEnum
    val effectiveDivision = resolvedProfile?.effectiveCareerDivision ?: "I"
    val baseColor = if (defaultColor == Color.Unspecified) appColors.textPrimary else defaultColor

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        when (effectiveTier) {
            RevoraRankTier.LEGEND -> {
                val transition = rememberInfiniteTransition(label = "legend_shimmer")
                val offset by transition.animateFloat(
                    initialValue = 0f,
                    targetValue = 400f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 3600, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "legend_shimmer_offset"
                )
                val brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFFDE68A),
                        Color(0xFFF59E0B),
                        Color(0xFFFB7185),
                        Color(0xFFFDE68A)
                    ),
                    start = Offset(offset, 0f),
                    end = Offset(offset + 220f, 40f)
                )
                Text(
                    text = username,
                    style = TextStyle(
                        brush = brush,
                        fontSize = fontSize,
                        fontWeight = FontWeight.Black
                    ),
                    maxLines = maxLines,
                    overflow = TextOverflow.Ellipsis
                )
            }
            RevoraRankTier.MASTER -> {
                val brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFC084FC),
                        Color(0xFF60A5FA),
                        Color(0xFFA855F7)
                    )
                )
                Text(
                    text = username,
                    style = TextStyle(
                        brush = brush,
                        fontSize = fontSize,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    maxLines = maxLines,
                    overflow = TextOverflow.Ellipsis
                )
            }
            else -> {
                Text(
                    text = username,
                    color = baseColor,
                    fontSize = fontSize,
                    fontWeight = fontWeight,
                    maxLines = maxLines,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (showMiniBadge && effectiveTier != null) {
            RevoraRankBadge(
                tier = effectiveTier,
                division = effectiveDivision,
                sizeDp = 18.dp
            )
        }
    }
}

/**
 * Interactive square/circular crop & preview dialog for Profile Picture uploads (Part 4).
 */
@Composable
fun AvatarCropPreviewDialog(
    uri: Uri,
    isUploading: Boolean,
    onConfirmCropAndUpload: (Bitmap) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val appColors = LocalAppColors.current
    var loadedBitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var loadError by remember(uri) { mutableStateOf<String?>(null) }
    var scale by remember(uri) { mutableFloatStateOf(1f) }
    var offsetX by remember(uri) { mutableFloatStateOf(0f) }
    var offsetY by remember(uri) { mutableFloatStateOf(0f) }

    LaunchedEffect(uri) {
        withContext(Dispatchers.IO) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalArgumentException("Could not open selected image.")
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                var sample = 1
                while (opts.outWidth / sample > 1200 || opts.outHeight / sample > 1200) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                    ?: throw IllegalArgumentException("Selected file is not a valid image.")
            }.onSuccess { bmp ->
                loadedBitmap = bmp
            }.onFailure { e ->
                loadError = e.message ?: "Unable to load selected photo."
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isUploading) onDismiss() },
        containerColor = appColors.surfaceElevated,
        title = {
            Text(
                text = "Preview & Crop Profile Picture",
                fontWeight = FontWeight.Black,
                fontSize = 16.sp,
                color = appColors.textPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Pinch or use the zoom slider to position your avatar inside the circular frame (512×512 HD).",
                    fontSize = 12.sp,
                    color = appColors.textSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(14.dp))

                Box(
                    modifier = Modifier
                        .size(220.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(appColors.backgroundPrimary)
                        .border(1.dp, appColors.borderSubtle, RoundedCornerShape(16.dp))
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 3.5f)
                                val maxOffset = 180f * (scale - 1f) + 60f
                                offsetX = (offsetX + pan.x).coerceIn(-maxOffset, maxOffset)
                                offsetY = (offsetY + pan.y).coerceIn(-maxOffset, maxOffset)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = loadedBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Avatar Crop Preview",
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offsetX,
                                    translationY = offsetY
                                )
                        )
                        // Circular crop guide overlay
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawCircle(
                                color = Color(0xFF38BDF8),
                                radius = size.minDimension * 0.44f,
                                style = Stroke(width = 2.5.dp.toPx())
                            )
                        }
                    } else if (loadError != null) {
                        Text(
                            text = loadError ?: "Failed to load image",
                            color = appColors.error,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(16.dp)
                        )
                    } else {
                        CircularProgressIndicator(color = appColors.primaryAction)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Zoom", fontSize = 11.sp, color = appColors.textSecondary)
                    Slider(
                        value = scale,
                        onValueChange = { scale = it.coerceIn(1f, 3.5f) },
                        valueRange = 1f..3.5f,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        scale = 1f
                        offsetX = 0f
                        offsetY = 0f
                    }) {
                        Text("Reset", fontSize = 11.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val src = loadedBitmap ?: return@Button
                    val cropped = createSquareCroppedBitmap(src, scale, offsetX, offsetY, 512)
                    onConfirmCropAndUpload(cropped)
                },
                enabled = loadedBitmap != null && !isUploading,
                colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                modifier = Modifier.testTag("confirm_avatar_crop_button")
            ) {
                if (isUploading) {
                    CircularProgressIndicator(
                        color = appColors.textOnAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Uploading...", color = appColors.textOnAccent, fontWeight = FontWeight.Bold)
                } else {
                    Text("Save Profile Picture", color = appColors.textOnAccent, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isUploading
            ) {
                Text("Cancel", color = appColors.textSecondary)
            }
        }
    )
}

private fun createSquareCroppedBitmap(
    source: Bitmap,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    targetSizePx: Int = 512
): Bitmap {
    return runCatching {
        val minSide = min(source.width, source.height).coerceAtLeast(1)
        val cropSide = (minSide / scale.coerceIn(1f, 3.5f)).roundToInt().coerceIn(1, minSide)
        val centerX = source.width / 2f - (offsetX / 220f) * (source.width / scale)
        val centerY = source.height / 2f - (offsetY / 220f) * (source.height / scale)
        val left = (centerX - cropSide / 2f).roundToInt().coerceIn(0, (source.width - cropSide).coerceAtLeast(0))
        val top = (centerY - cropSide / 2f).roundToInt().coerceIn(0, (source.height - cropSide).coerceAtLeast(0))
        val square = Bitmap.createBitmap(source, left, top, cropSide, cropSide)
        Bitmap.createScaledBitmap(square, targetSizePx, targetSizePx, true)
    }.getOrDefault(source)
}

/**
 * Prominent Entry Card inside Profile screen that opens the full Ranked & Missions experience (Part 7.1).
 */
@Composable
fun RevoraRankedEntryCard(
    profile: PlayerRankedProfileDto,
    activeSeason: RankedSeasonDto,
    claimableMissionsCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appColors = LocalAppColors.current
    val palette = remember(profile.careerTierEnum) { getRankMaterialPalette(profile.careerTierEnum) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("profile_ranked_entry_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = appColors.surface),
        border = BorderStroke(1.dp, palette.labelAccent.copy(alpha = 0.40f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            // Header strip: REVORA RANKED + Season label + Claimable indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "REVORA RANKED",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.labelAccent,
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        text = "•",
                        fontSize = 11.sp,
                        color = appColors.textTertiary
                    )
                    Text(
                        text = activeSeason.effectiveName,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = appColors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (claimableMissionsCount > 0) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xFF22C55E).copy(alpha = 0.16f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "$claimableMissionsCount Claimable",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF22C55E)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Emblem + Rank Title + RP & Matches + Open CTA
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!profile.isUnranked) {
                    RevoraRankBadge(
                        tier = profile.careerTierEnum,
                        division = profile.effectiveCareerDivision,
                        sizeDp = 56.dp
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(appColors.cardElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "UR",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = appColors.textSecondary
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = profile.formattedCareerRank,
                        fontSize = 20.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.Bold,
                        color = appColors.textPrimary
                    )
                    Text(
                        text = "${profile.careerRp} RP • ${profile.verifiedMatchesCompleted} Verified Matches",
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                        color = appColors.textSecondary
                    )
                    if (profile.equippedTitle.isNotBlank()) {
                        Text(
                            text = "Title: ${profile.equippedTitle}",
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = palette.labelAccent
                        )
                    }
                }
                Text(
                    text = "Open →",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = appColors.primaryAction
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            LinearProgressIndicator(
                progress = { if (profile.isUnranked) 0f else profile.progressFraction.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = palette.labelAccent,
                trackColor = appColors.cardElevated
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        profile.isUnranked -> "Complete a verified tournament match to earn your official Revora Rank"
                        profile.careerTierEnum == RevoraRankTier.LEGEND -> "Max Rank Reached • ${profile.careerRp} RP"
                        else -> "Next: ${profile.nextTierLabel} (${profile.careerRp} / ${profile.rpRequiredForNext} RP)"
                    },
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = appColors.textSecondary,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                Text(
                    text = if (profile.isUnranked) "0%" else "${(profile.progressFraction * 100).roundToInt()}%",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.labelAccent
                )
            }
        }
    }
}

/**
 * Full Ranked Progression & Interactive Missions Experience inside Profile > Ranked (Part 7 & Part 8).
 * Redesigned for Revora 2026 with open editorial sections, horizontal metric strips, and server-synced missions.
 */
@Composable
fun RevoraRankedFullScreen(
    profile: PlayerRankedProfileDto,
    activeSeason: RankedSeasonDto,
    tierConfigs: List<RankTierConfigDto>,
    missionsWithProgress: List<Pair<MissionDto, PlayerMissionProgressDto>>,
    rpLedger: List<PlayerRpLedgerEntryDto>,
    seasonHistory: List<PlayerSeasonHistoryDto>,
    onClaimMissionReward: (String) -> Unit,
    onEquipTitle: (String) -> Unit,
    onBack: () -> Unit,
    onUpdateFeaturedBadges: (List<String>) -> Unit = {},
    isOfflineFallback: Boolean = false,
    onOpenMissions: () -> Unit = {}
) {
    val appColors = LocalAppColors.current
    val palette = remember(profile.careerTierEnum) { getRankMaterialPalette(profile.careerTierEnum) }
    var selectedMissionTab by remember { mutableStateOf("ALL") }

    // Trigger server-side mission progress refresh whenever Ranked & Missions opens
    LaunchedEffect(Unit) {
        onOpenMissions()
    }

    val availableTitles = remember(profile, missionsWithProgress) {
        buildList {
            add("Competitor")
            if (profile.careerTierEnum.orderIndex >= RevoraRankTier.SILVER.orderIndex || profile.verifiedMatchesCompleted >= 1) add("Silver Vanguard")
            if (profile.careerTierEnum.orderIndex >= RevoraRankTier.GOLD.orderIndex || profile.verifiedMatchesCompleted >= 3) add("Gold Striker")
            if (profile.careerTierEnum.orderIndex >= RevoraRankTier.PLATINUM.orderIndex) add("Platinum Tactician")
            if (profile.careerTierEnum.orderIndex >= RevoraRankTier.DIAMOND.orderIndex) add("Diamond Executioner")
            if (profile.careerTierEnum.orderIndex >= RevoraRankTier.MASTER.orderIndex) add("Revora Master")
            if (profile.careerTierEnum.orderIndex >= RevoraRankTier.LEGEND.orderIndex) add("Apex Legend")
            missionsWithProgress.filter { it.second.isClaimed && it.second.rewardTitleSnapshot.isNotBlank() }
                .forEach { add(it.second.rewardTitleSnapshot) }
        }.distinct()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.backgroundPrimary)
            .padding(horizontal = 20.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Top Header Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("ranked_back_button")) {
                        Icon(
                            imageVector = RevoraIcons.Back,
                            contentDescription = "Back to Profile",
                            tint = appColors.textPrimary
                        )
                    }
                    Column {
                        Text(
                            text = "COMPETITIVE RANKED",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = appColors.textPrimary
                        )
                        Text(
                            text = "${activeSeason.effectiveName} • Official Career & Seasonal Ladder",
                            fontSize = 12.sp,
                            color = appColors.textSecondary
                        )
                    }
                }
                if (!profile.isUnranked) {
                    RevoraRankBadge(
                        tier = profile.careerTierEnum,
                        division = profile.effectiveCareerDivision,
                        sizeDp = 42.dp
                    )
                }
            }
        }

        // Offline Fallback Indicator Banner (shown only when remote fetch failed)
        if (isOfflineFallback) {
            item {
                RevoraOfflineFallbackBanner(
                    isVisible = true,
                    onRetry = onOpenMissions
                )
            }
        }

        // 7.2 Focal Hero Rank Surface (Single selective elevated surface)
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = appColors.surface,
                border = BorderStroke(1.dp, palette.labelAccent.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (!profile.isUnranked) {
                            RevoraRankBadge(
                                tier = profile.careerTierEnum,
                                division = profile.effectiveCareerDivision,
                                sizeDp = 72.dp
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(appColors.cardElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "UR",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = appColors.textSecondary
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "EQUIPPED TITLE • ${profile.equippedTitle.uppercase()}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.labelAccent,
                                letterSpacing = 0.6.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = profile.formattedCareerRank,
                                fontSize = 26.sp,
                                lineHeight = 32.sp,
                                fontWeight = FontWeight.Bold,
                                color = appColors.textPrimary
                            )
                            Text(
                                text = "${profile.careerRp} Career RP • Peak: ${profile.peakCareerRank}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = appColors.textSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    LinearProgressIndicator(
                        progress = { if (profile.isUnranked) 0f else profile.progressFraction.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = palette.labelAccent,
                        trackColor = appColors.cardElevated
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val rpDeltaNeeded = (profile.rpRequiredForNext - profile.careerRp).coerceAtLeast(0)
                        Text(
                            text = when {
                                profile.isUnranked -> "Complete a verified tournament match to earn your official Revora Rank"
                                profile.careerTierEnum == RevoraRankTier.LEGEND -> "Apex Rank Reached — Defend Your Standing"
                                else -> "Next: ${profile.nextTierLabel} (${if (rpDeltaNeeded > 0) "$rpDeltaNeeded RP needed" else "RP Met"})"
                            },
                            fontSize = 12.sp,
                            color = appColors.textSecondary,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        Text(
                            text = "${profile.careerRp} / ${profile.rpRequiredForNext} RP",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = appColors.textPrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(thickness = 0.5.dp, color = appColors.divider)
                    Spacer(modifier = Modifier.height(14.dp))

                    // Open Career vs Seasonal Rank Comparison Row (De-boxed)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (!profile.isUnranked) {
                                RevoraRankBadge(
                                    tier = profile.careerTierEnum,
                                    division = profile.effectiveCareerDivision,
                                    sizeDp = 32.dp
                                )
                            }
                            Column {
                                Text(
                                    text = "CAREER RANK",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = appColors.textTertiary
                                )
                                Text(
                                    text = profile.formattedCareerRank,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = appColors.textPrimary
                                )
                                Text(
                                    text = "${profile.careerRp} RP • Lifetime",
                                    fontSize = 11.sp,
                                    color = appColors.textSecondary
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .width(0.5.dp)
                                .height(42.dp)
                                .background(appColors.divider)
                        )

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (!profile.isUnranked && !profile.formattedSeasonalRank.equals("Unranked", ignoreCase = true)) {
                                RevoraRankBadge(
                                    tier = profile.seasonalTierEnum,
                                    division = profile.seasonalDivision,
                                    sizeDp = 32.dp
                                )
                            }
                            Column {
                                Text(
                                    text = "SEASONAL RANK",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = appColors.textTertiary
                                )
                                Text(
                                    text = profile.formattedSeasonalRank,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = appColors.textPrimary
                                )
                                Text(
                                    text = "${profile.seasonalRp} RP • ${activeSeason.effectiveName}",
                                    fontSize = 11.sp,
                                    color = appColors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 7.3 Open Editorial Verified Competitive Statistics Strip (No nested stat boxes)
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "VERIFIED COMPETITIVE TELEMETRY",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = appColors.textSecondary,
                    letterSpacing = 0.6.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RankedStatBox("Matches", "${profile.verifiedMatchesCompleted}", Modifier.weight(1f))
                    Box(modifier = Modifier.width(0.5.dp).height(32.dp).background(appColors.divider))
                    RankedStatBox("Wins (#1)", "${profile.verifiedWins}", Modifier.weight(1f))
                    Box(modifier = Modifier.width(0.5.dp).height(32.dp).background(appColors.divider))
                    RankedStatBox("Top-10", "${profile.verifiedTopPlacements}", Modifier.weight(1f))
                    Box(modifier = Modifier.width(0.5.dp).height(32.dp).background(appColors.divider))
                    RankedStatBox("Kills", "${profile.verifiedKills}", Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(thickness = 0.5.dp, color = appColors.divider)
            }
        }

        // 7.4 Rank Journey / Tier Ladder (Bronze -> Legend)
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "RANK PROGRESSION LADDER",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = appColors.textSecondary,
                    letterSpacing = 0.6.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                val majorTiers = remember(tierConfigs) {
                    RevoraRankTier.entries.map { tier ->
                        val entryCfg = tierConfigs
                            .filter { it.tierEnum == tier }
                            .minByOrNull { it.effectiveSortOrder }
                            ?: RevoraRankedEngine.DEFAULT_TIER_CONFIGS.first { it.tierEnum == tier }
                        tier to entryCfg
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(majorTiers) { (tier, cfg) ->
                        val isUnlocked = !profile.isUnranked && profile.careerTierEnum.orderIndex >= tier.orderIndex
                        val isCurrent = !profile.isUnranked && profile.careerTierEnum == tier
                        val tierPal = getRankMaterialPalette(tier)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isCurrent) tierPal.labelAccent.copy(alpha = 0.14f) else appColors.surface,
                            border = BorderStroke(
                                width = if (isCurrent) 1.5.dp else 0.5.dp,
                                color = if (isCurrent) tierPal.labelAccent else appColors.divider
                            ),
                            modifier = Modifier.width(126.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                RevoraRankBadge(tier = tier, division = if (tier.hasDivisions) "III" else "", sizeDp = 42.dp)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = tier.displayName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = if (isUnlocked) appColors.textPrimary else appColors.textSecondary
                                )
                                Text(
                                    text = "${cfg.minRp} RP",
                                    fontSize = 11.sp,
                                    color = appColors.textSecondary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = when {
                                        isCurrent -> "CURRENT"
                                        isUnlocked -> "UNLOCKED"
                                        else -> "LOCKED"
                                    },
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isCurrent) tierPal.labelAccent else if (isUnlocked) Color(0xFF22C55E) else appColors.textTertiary
                                )
                            }
                        }
                    }
                }
            }
        }

        // 7.5 Interactive Missions Section (Part 8 — Open Editorial Layout)
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "COMPETITIVE MISSIONS",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = appColors.textPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Complete verified matches to progress automatically and claim RP, badges & rank titles.",
                    fontSize = 12.sp,
                    color = appColors.textSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))

                val categories = listOf("ALL", "DAILY", "WEEKLY", "RANK", "SEASONAL", "HISTORY")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedMissionTab == cat,
                            onClick = { selectedMissionTab = cat },
                            label = { Text(cat, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = appColors.primaryAction.copy(alpha = 0.16f),
                                selectedLabelColor = appColors.primaryAction
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                val filteredMissions = remember(missionsWithProgress, selectedMissionTab) {
                    when (selectedMissionTab) {
                        "ALL" -> missionsWithProgress.filter { !it.second.isClaimed }
                        "HISTORY" -> missionsWithProgress.filter { it.second.isClaimed }
                        else -> missionsWithProgress.filter {
                            it.first.category.equals(selectedMissionTab, ignoreCase = true)
                        }
                    }
                }

                if (filteredMissions.isEmpty()) {
                    Text(
                        text = if (selectedMissionTab == "HISTORY") {
                            "No claimed missions yet. Complete a mission above and claim its reward!"
                        } else {
                            "All missions in this category have been claimed."
                        },
                        fontSize = 13.sp,
                        color = appColors.textSecondary,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        filteredMissions.forEachIndexed { index, (mission, prog) ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 14.dp)
                                    .testTag("mission_row_${mission.id}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 12.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = mission.category.uppercase(),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = appColors.primaryAction,
                                                letterSpacing = 0.5.sp
                                            )
                                            Text(
                                                text = "•",
                                                fontSize = 10.sp,
                                                color = appColors.textTertiary
                                            )
                                            val rewardsLabel = buildList {
                                                if (prog.rewardRpSnapshot > 0) add("+${prog.rewardRpSnapshot} RP")
                                                if (prog.rewardTitleSnapshot.isNotBlank()) add("Title: ${prog.rewardTitleSnapshot}")
                                                if (prog.rewardBadgeSnapshot.isNotBlank()) add("Badge")
                                            }.joinToString(" • ").ifBlank { "Rank Progression" }
                                            Text(
                                                text = rewardsLabel,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = appColors.secondaryAccent
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = mission.title,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            lineHeight = 20.sp,
                                            color = appColors.textPrimary
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = mission.description,
                                            fontSize = 13.sp,
                                            lineHeight = 18.sp,
                                            color = appColors.textSecondary
                                        )
                                    }

                                    when {
                                        prog.isClaimed -> {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0xFF22C55E).copy(alpha = 0.14f))
                                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Text(
                                                    text = "CLAIMED ✓",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF22C55E)
                                                )
                                            }
                                        }
                                        prog.isExpired -> {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(appColors.error.copy(alpha = 0.14f))
                                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Text(
                                                    text = "EXPIRED",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = appColors.error
                                                )
                                            }
                                        }
                                        prog.isClaimable -> {
                                            Button(
                                                onClick = { onClaimMissionReward(mission.id) },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E)),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                                modifier = Modifier.testTag("claim_mission_${mission.id}")
                                            ) {
                                                Text(
                                                    text = "Claim Reward",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White
                                                )
                                            }
                                        }
                                        else -> {
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    text = "${prog.currentValue} / ${prog.targetValueSnapshot}",
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = appColors.primaryAction
                                                )
                                                Text(
                                                    text = prog.status,
                                                    fontSize = 10.sp,
                                                    color = appColors.textTertiary
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                LinearProgressIndicator(
                                    progress = { prog.progressFraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                    color = when {
                                        prog.isClaimable || prog.isClaimed -> Color(0xFF22C55E)
                                        prog.isExpired -> appColors.error
                                        else -> appColors.primaryAction
                                    },
                                    trackColor = appColors.cardElevated
                                )
                            }
                            if (index < filteredMissions.lastIndex) {
                                HorizontalDivider(thickness = 0.5.dp, color = appColors.divider)
                            }
                        }
                    }
                }
            }
        }

        // 7.6 Titles & Achievements
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(thickness = 0.5.dp, color = appColors.divider)
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "COMPETITIVE TITLES",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = appColors.textSecondary,
                    letterSpacing = 0.6.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(availableTitles) { title ->
                        val isEquipped = profile.equippedTitle.equals(title, ignoreCase = true)
                        FilterChip(
                            selected = isEquipped,
                            onClick = { onEquipTitle(title) },
                            label = {
                                Text(
                                    text = if (isEquipped) "★ $title (Equipped)" else title,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        )
                    }
                }
            }
        }

        // 7.7 RP Ledger & Season History (Open Editorial List)
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(thickness = 0.5.dp, color = appColors.divider)
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "VERIFIED RP LEDGER",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = appColors.textSecondary,
                    letterSpacing = 0.6.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                if (rpLedger.isEmpty()) {
                    Text(
                        text = "Complete your first verified tournament match to earn RP and unlock Silver rank!",
                        fontSize = 13.sp,
                        color = appColors.textSecondary
                    )
                } else {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        rpLedger.take(10).forEachIndexed { idx, entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp)
                                ) {
                                    val entryTitle = entry.reason.ifBlank {
                                        "${entry.effectiveSourceType}: ${entry.effectiveSourceId}"
                                    }
                                    val transitionSub = if (entry.rankBefore.isNotBlank() && entry.rankAfter.isNotBlank()) {
                                        "${entry.rankBefore} → ${entry.rankAfter} • ${entry.createdAt}"
                                    } else {
                                        entry.createdAt
                                    }
                                    Text(
                                        text = entryTitle,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        color = appColors.textPrimary
                                    )
                                    Text(
                                        text = transitionSub,
                                        fontSize = 11.sp,
                                        color = appColors.textSecondary
                                    )
                                }
                                Text(
                                    text = if (entry.rpDelta >= 0) "+${entry.rpDelta} RP" else "${entry.rpDelta} RP",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = if (entry.rpDelta >= 0) Color(0xFF22C55E) else appColors.error
                                )
                            }
                            if (idx < minOf(rpLedger.size, 10) - 1) {
                                HorizontalDivider(thickness = 0.5.dp, color = appColors.divider)
                            }
                        }
                    }
                }

                if (seasonHistory.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(thickness = 0.5.dp, color = appColors.divider)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "PAST SEASON ARCHIVE",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = appColors.textSecondary,
                        letterSpacing = 0.6.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    seasonHistory.forEach { sh ->
                        val seasonLabel = sh.seasonName.ifBlank { "Season (${sh.seasonId.take(8)})" }
                        val divPart = sh.finalDivision?.trim()?.takeIf { it.isNotEmpty() }?.let { " $it" } ?: ""
                        Text(
                            text = "$seasonLabel: Final ${sh.finalRank}$divPart (${sh.effectiveFinalRp} RP) • ${sh.matchesPlayed} Matches • ${sh.wins} Wins",
                            fontSize = 12.sp,
                            color = appColors.textSecondary,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RankedStatBox(label: String, value: String, modifier: Modifier = Modifier) {
    val appColors = LocalAppColors.current
    Column(
        modifier = modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            color = appColors.textPrimary
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            color = appColors.textSecondary,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Admin Control Center Section for Rank, Season & Mission Management (Part 9).
 * Includes:
 * 1. Season creation, editing, and transactional `transition_ranked_season` transition.
 * 2. Interactive Rank Tier Config editor persisting all 13 `rank_tier_configs` fields.
 * 3. Mission creation and editing persisting all 21 `public.missions` fields.
 */
@Composable
fun AdminRankAndSeasonSection(
    activeSeason: RankedSeasonDto,
    seasons: List<RankedSeasonDto>,
    tierConfigs: List<RankTierConfigDto>,
    missions: List<MissionDto>,
    onSaveSeason: (RankedSeasonDto) -> Unit,
    onCloseSeasonAndStartNext: (RankedSeasonDto, RankedSeasonDto) -> Unit,
    onSaveTierConfig: (RankTierConfigDto) -> Unit,
    onSaveMission: (MissionDto) -> Unit,
    isTransitioningSeason: Boolean = false,
    onActivateSeason: (RankedSeasonDto) -> Unit = {}
) {
    val appColors = LocalAppColors.current

    // 1. Season Editor State
    var editingSeasonId by remember(activeSeason) { mutableStateOf(activeSeason.id) }
    var seasonNumberText by remember(activeSeason) { mutableStateOf(activeSeason.effectiveSeasonNumber.toString()) }
    var seasonName by remember(activeSeason) { mutableStateOf(activeSeason.effectiveName) }
    var seasonSubtitle by remember(activeSeason) { mutableStateOf(activeSeason.subtitle) }
    var seasonStart by remember(activeSeason) { mutableStateOf(activeSeason.effectiveStartDate) }
    var seasonEnd by remember(activeSeason) { mutableStateOf(activeSeason.effectiveEndDate) }
    var seasonStatus by remember(activeSeason) { mutableStateOf(activeSeason.effectiveStatus) }
    var pendingTransitionSeason by remember { mutableStateOf<Pair<RankedSeasonDto, Boolean>?>(null) } // Pair(targetSeason, isCloseAndNext)

    // 2. Interactive Rank-Tier Config Editor State
    var editingTierConfig by remember { mutableStateOf<RankTierConfigDto?>(null) }

    // 3. Mission Creator / Editor State (supports creating new or editing existing mission with all 21 columns)
    var editingMission by remember { mutableStateOf<MissionDto?>(null) }
    var missionCode by remember { mutableStateOf("") }
    var missionTitle by remember { mutableStateOf("") }
    var missionDesc by remember { mutableStateOf("") }
    var missionCategory by remember { mutableStateOf("DAILY") }
    var missionMetric by remember { mutableStateOf("VERIFIED_MATCHES") }
    var missionTarget by remember { mutableStateOf("1") }
    var missionMinRank by remember { mutableStateOf("Bronze") }
    var missionMaxRank by remember { mutableStateOf("Legend") }
    var missionRewardRp by remember { mutableStateOf("25") }
    var missionRewardTitle by remember { mutableStateOf("") }
    var missionRewardBadgeCode by remember { mutableStateOf("") }
    var missionRewardBadgeUrl by remember { mutableStateOf("") }
    var missionStatus by remember { mutableStateOf("PUBLISHED") }
    var missionPublishAt by remember { mutableStateOf("") }
    var missionExpiresAt by remember { mutableStateOf("") }

    pendingTransitionSeason?.let { (targetSeason, isCloseAndNext) ->
        AlertDialog(
            onDismissRequest = { if (!isTransitioningSeason) pendingTransitionSeason = null },
            title = {
                Text(
                    text = if (isCloseAndNext) "Close Season & Start Next?" else "Publish & Activate Season?",
                    fontWeight = FontWeight.Black,
                    color = appColors.textPrimary
                )
            },
            text = {
                Text(
                    text = "Activating '${targetSeason.effectiveName}' (#${targetSeason.effectiveSeasonNumber}) will archive '${activeSeason.effectiveName}' standings, reset ONLY players' Seasonal RP to 0, and preserve Career RP and lifetime match stats.",
                    color = appColors.textSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingTransitionSeason = null
                        if (isCloseAndNext) {
                            onCloseSeasonAndStartNext(
                                activeSeason.copy(status = "CLOSED", isActive = false),
                                targetSeason
                            )
                        } else {
                            onActivateSeason(targetSeason)
                        }
                    },
                    enabled = !isTransitioningSeason,
                    colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                    modifier = Modifier.testTag("btn_confirm_season_transition")
                ) {
                    Text("Confirm Activation", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingTransitionSeason = null },
                    enabled = !isTransitioningSeason
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // 9.1 Season Management Surface
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = appColors.surface,
            border = BorderStroke(0.5.dp, appColors.divider)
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SEASON MANAGEMENT",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = appColors.primaryAction
                        )
                        Text(
                            text = "Active: ${activeSeason.effectiveName} (#${activeSeason.effectiveSeasonNumber}) • ${activeSeason.effectiveStatus}",
                            fontSize = 12.sp,
                            color = appColors.textSecondary
                        )
                    }
                    TextButton(
                        onClick = {
                            val nextNum = (seasons.maxOfOrNull { it.effectiveSeasonNumber } ?: activeSeason.effectiveSeasonNumber) + 1
                            val isoFmt = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
                                timeZone = java.util.TimeZone.getTimeZone("UTC")
                            }
                            val nowMs = System.currentTimeMillis()
                            val startCandidate = activeSeason.effectiveEndDate.takeIf { it.isNotBlank() }
                                ?: isoFmt.format(java.util.Date(nowMs))
                            val startMs = runCatching { java.time.Instant.parse(startCandidate).toEpochMilli() }.getOrNull() ?: nowMs
                            val endMs = maxOf(startMs, nowMs) + 90L * 24L * 60L * 60L * 1000L
                            editingSeasonId = ""
                            seasonNumberText = nextNum.toString()
                            seasonName = "Season $nextNum: Competitive Ascent"
                            seasonSubtitle = "Official Revora Ranked Season $nextNum"
                            seasonStart = startCandidate
                            seasonEnd = isoFmt.format(java.util.Date(endMs))
                            seasonStatus = "DRAFT"
                        },
                        enabled = !isTransitioningSeason,
                        modifier = Modifier.testTag("btn_prepare_new_season")
                    ) {
                        Text("+ New Season", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (seasons.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        seasons.sortedByDescending { it.effectiveSeasonNumber }.forEach { s ->
                            val isSelected = editingSeasonId.isNotBlank() && editingSeasonId.equals(s.id, ignoreCase = true)
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    editingSeasonId = s.id
                                    seasonNumberText = s.effectiveSeasonNumber.toString()
                                    seasonName = s.effectiveName
                                    seasonSubtitle = s.subtitle
                                    seasonStart = s.effectiveStartDate
                                    seasonEnd = s.effectiveEndDate
                                    seasonStatus = s.effectiveStatus
                                },
                                label = {
                                    Text(
                                        text = "S${s.effectiveSeasonNumber}: ${s.effectiveName} (${s.effectiveStatus})",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                modifier = Modifier.testTag("select_season_${s.id}")
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = seasonNumberText,
                        onValueChange = { seasonNumberText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Season #") },
                        singleLine = true,
                        modifier = Modifier
                            .width(104.dp)
                            .testTag("input_season_number")
                    )
                    OutlinedTextField(
                        value = seasonName,
                        onValueChange = { seasonName = it },
                        label = { Text("Season Title") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_season_name")
                    )
                }
                OutlinedTextField(
                    value = seasonSubtitle,
                    onValueChange = { seasonSubtitle = it },
                    label = { Text("Season Subtitle") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_season_subtitle")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = seasonStart,
                        onValueChange = { seasonStart = it },
                        label = { Text("Start ISO UTC") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = seasonEnd,
                        onValueChange = { seasonEnd = it },
                        label = { Text("End ISO UTC") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("ACTIVE", "SCHEDULED", "DRAFT", "CLOSED").forEach { st ->
                        FilterChip(
                            selected = seasonStatus.equals(st, ignoreCase = true),
                            onClick = { seasonStatus = st },
                            label = { Text(st, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                        )
                    }
                }

                val builtDraftSeason = remember(
                    editingSeasonId,
                    seasonNumberText,
                    seasonName,
                    seasonSubtitle,
                    seasonStart,
                    seasonEnd,
                    seasonStatus,
                    seasons,
                    activeSeason
                ) {
                    val resolvedNum = seasonNumberText.toIntOrNull()?.coerceAtLeast(1) ?: activeSeason.effectiveSeasonNumber
                    val baseSeason = seasons.firstOrNull { it.id == editingSeasonId } ?: RankedSeasonDto()
                    baseSeason.copy(
                        id = editingSeasonId.ifBlank { java.util.UUID.randomUUID().toString() },
                        seasonNumber = resolvedNum,
                        name = seasonName.trim().ifBlank { "Season $resolvedNum" },
                        displayName = seasonName.trim().ifBlank { "Season $resolvedNum" },
                        subtitle = seasonSubtitle.trim(),
                        startDate = seasonStart.trim(),
                        startsAt = seasonStart.trim(),
                        endDate = seasonEnd.trim(),
                        endsAt = seasonEnd.trim(),
                        status = seasonStatus.trim().uppercase(),
                        isActive = seasonStatus.equals("ACTIVE", ignoreCase = true)
                    ).normalizedForCompatibility()
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = { onSaveSeason(builtDraftSeason) },
                        enabled = !isTransitioningSeason,
                        colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("btn_save_season_config")
                    ) {
                        Text(
                            text = if (editingSeasonId.isBlank()) "Create Season" else "Save Config",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    val selectedIsNonActive = !builtDraftSeason.id.equals(activeSeason.id, ignoreCase = true) &&
                        !builtDraftSeason.effectiveStatus.equals("ACTIVE", ignoreCase = true)
                    if (selectedIsNonActive) {
                        Button(
                            onClick = { pendingTransitionSeason = builtDraftSeason to false },
                            enabled = !isTransitioningSeason,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_publish_activate_season")
                        ) {
                            if (isTransitioningSeason) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text("Publish & Activate", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                val selectedExisting = seasons.firstOrNull {
                                    editingSeasonId.isNotBlank() &&
                                        it.id.equals(editingSeasonId, ignoreCase = true) &&
                                        !it.id.equals(activeSeason.id, ignoreCase = true)
                                } ?: seasons
                                    .filter { !it.isCurrentlyActive && !it.id.equals(activeSeason.id, ignoreCase = true) }
                                    .maxByOrNull { it.effectiveSeasonNumber }
                                val nextNum = selectedExisting?.effectiveSeasonNumber ?: (activeSeason.effectiveSeasonNumber + 1)
                                val isoFmt = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
                                    timeZone = java.util.TimeZone.getTimeZone("UTC")
                                }
                                val nowMs = System.currentTimeMillis()
                                val nextStart = activeSeason.effectiveEndDate.ifBlank { isoFmt.format(java.util.Date(nowMs)) }
                                val nextStartMs = runCatching { java.time.Instant.parse(nextStart).toEpochMilli() }.getOrNull() ?: nowMs
                                val nextEnd = isoFmt.format(java.util.Date(maxOf(nextStartMs, nowMs) + 90L * 24L * 60L * 60L * 1000L))
                                val nextSeason = (selectedExisting ?: RankedSeasonDto(
                                    id = java.util.UUID.randomUUID().toString(),
                                    seasonNumber = nextNum,
                                    name = "Season $nextNum: Competitive Ascent",
                                    subtitle = "Official Revora Ranked Season $nextNum",
                                    startDate = nextStart,
                                    endDate = nextEnd,
                                    status = "SCHEDULED"
                                )).normalizedForCompatibility()
                                pendingTransitionSeason = nextSeason to true
                            },
                            enabled = !isTransitioningSeason,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_close_and_start_next_season")
                        ) {
                            if (isTransitioningSeason) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = appColors.primaryAction,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text("Close & Start Next", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        // 9.2 Rank & RP Configuration (Interactive Editor for all 17 tiers)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = appColors.surface,
            border = BorderStroke(0.5.dp, appColors.divider)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "RANK TIER RP & PROMOTION THRESHOLDS",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = appColors.primaryAction
                )
                Text(
                    text = "Tap any rank tier to configure its RP threshold, match bonus, kill bonus, and demotion protection.",
                    fontSize = 12.sp,
                    color = appColors.textSecondary
                )

                val currentEditingTier = editingTierConfig
                if (currentEditingTier != null) {
                    RankTierConfigInlineEditor(
                        config = currentEditingTier,
                        onSave = { updated ->
                            onSaveTierConfig(updated)
                            editingTierConfig = null
                        },
                        onCancel = { editingTierConfig = null }
                    )
                }

                tierConfigs.sortedBy { it.effectiveSortOrder }.forEachIndexed { idx, cfg ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { editingTierConfig = cfg }
                            .padding(vertical = 8.dp)
                            .testTag("edit_tier_${cfg.effectiveTierKey}"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            RevoraRankBadge(tier = cfg.tierEnum, division = cfg.effectiveDivision, sizeDp = 28.dp)
                            Column {
                                Text(
                                    text = cfg.formattedLabel,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = appColors.textPrimary
                                )
                                Text(
                                    text = "Min: ${cfg.minRp} RP • Part: +${cfg.participationRpBonus} • Win: +${cfg.winRpBonus} • Top10: +${cfg.top10RpBonus} • Kill: +${cfg.perKillRpBonus}",
                                    fontSize = 11.sp,
                                    color = appColors.textSecondary
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (cfg.allowDemotion) "Demotion (-${cfg.demotionLossRp})" else "Protected",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (cfg.allowDemotion) appColors.warning else Color(0xFF22C55E)
                            )
                            Text(
                                text = "Edit",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = appColors.primaryAction
                            )
                        }
                    }
                    if (idx < tierConfigs.lastIndex) {
                        HorizontalDivider(thickness = 0.5.dp, color = appColors.divider)
                    }
                }
            }
        }

        // 9.3 Mission Management (Full 21-column create & edit)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = appColors.surface,
            border = BorderStroke(0.5.dp, appColors.divider)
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
                        text = if (editingMission != null) "EDIT MISSION (v${editingMission!!.version})" else "MISSION MANAGEMENT",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = appColors.primaryAction
                    )
                    if (editingMission != null) {
                        TextButton(
                            onClick = {
                                editingMission = null
                                missionCode = ""
                                missionTitle = ""
                                missionDesc = ""
                                missionCategory = "DAILY"
                                missionMetric = "VERIFIED_MATCHES"
                                missionTarget = "1"
                                missionMinRank = "Bronze"
                                missionMaxRank = "Legend"
                                missionRewardRp = "25"
                                missionRewardTitle = ""
                                missionRewardBadgeCode = ""
                                missionRewardBadgeUrl = ""
                                missionStatus = "PUBLISHED"
                                missionPublishAt = ""
                                missionExpiresAt = ""
                            }
                        ) {
                            Text("Cancel Edit", fontSize = 12.sp)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = missionTitle,
                        onValueChange = { missionTitle = it },
                        label = { Text("Mission Title") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_mission_title")
                    )
                    OutlinedTextField(
                        value = missionCode,
                        onValueChange = { missionCode = it.uppercase() },
                        label = { Text("Code (Optional)") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_mission_code")
                    )
                }
                OutlinedTextField(
                    value = missionDesc,
                    onValueChange = { missionDesc = it },
                    label = { Text("Mission Description") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_mission_desc")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = missionCategory,
                        onValueChange = { missionCategory = it.uppercase() },
                        label = { Text("Category (DAILY/WEEKLY/RANK/SEASONAL)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = missionMetric,
                        onValueChange = { missionMetric = it.uppercase() },
                        label = { Text("Metric (VERIFIED_MATCHES/VERIFIED_KILLS/WINS)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = missionTarget,
                        onValueChange = { missionTarget = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Target Count") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_mission_target")
                    )
                    OutlinedTextField(
                        value = missionRewardRp,
                        onValueChange = { missionRewardRp = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Reward RP") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_mission_reward_rp")
                    )
                    OutlinedTextField(
                        value = missionRewardTitle,
                        onValueChange = { missionRewardTitle = it },
                        label = { Text("Reward Title") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = missionMinRank,
                        onValueChange = { missionMinRank = it },
                        label = { Text("Min Rank Tier") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = missionMaxRank,
                        onValueChange = { missionMaxRank = it },
                        label = { Text("Max Rank Tier") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = missionRewardBadgeCode,
                        onValueChange = { missionRewardBadgeCode = it },
                        label = { Text("Badge Code") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Button(
                    onClick = {
                        if (missionTitle.isNotBlank()) {
                            val prior = editingMission
                            val resolvedCode = missionCode.trim().ifBlank {
                                prior?.code?.takeIf { it.isNotBlank() }
                                    ?: "MISSION_${missionTitle.trim().uppercase().replace(Regex("[^A-Z0-9]+"), "_").take(24)}"
                            }
                            val resolvedId = prior?.id?.takeIf { it.isNotBlank() }
                                ?: "mission_${resolvedCode.lowercase().replace(Regex("[^a-z0-9_]+"), "_")}"
                            val resolvedVersion = if (prior != null) prior.version + 1 else 1
                            onSaveMission(
                                MissionDto(
                                    id = resolvedId,
                                    code = resolvedCode,
                                    version = resolvedVersion,
                                    title = missionTitle.trim(),
                                    description = missionDesc.trim().ifBlank { missionTitle.trim() },
                                    category = missionCategory.trim().ifBlank { "DAILY" },
                                    metricType = missionMetric.trim().ifBlank { "VERIFIED_MATCHES" },
                                    targetValue = missionTarget.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                                    minRankTier = missionMinRank.trim().ifBlank { "Bronze" },
                                    maxRankTier = missionMaxRank.trim().ifBlank { "Legend" },
                                    rewardRp = missionRewardRp.toIntOrNull()?.coerceAtLeast(0) ?: 25,
                                    rewardTitle = missionRewardTitle.trim(),
                                    rewardBadgeCode = missionRewardBadgeCode.trim(),
                                    rewardBadgeImageUrl = missionRewardBadgeUrl.trim(),
                                    status = missionStatus.trim().ifBlank { "PUBLISHED" },
                                    publishAt = missionPublishAt.trim(),
                                    expiresAt = missionExpiresAt.trim().ifBlank { null },
                                    seasonId = prior?.seasonId ?: activeSeason.id.ifBlank { null },
                                    createdBy = prior?.createdBy,
                                    createdAt = prior?.createdAt,
                                    updatedAt = prior?.updatedAt
                                )
                            )
                            editingMission = null
                            missionCode = ""
                            missionTitle = ""
                            missionDesc = ""
                            missionRewardTitle = ""
                            missionRewardBadgeCode = ""
                            missionRewardBadgeUrl = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                    modifier = Modifier.testTag("btn_publish_mission")
                ) {
                    Text(
                        text = if (editingMission != null) "Save Mission Changes" else "Publish New Mission",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                missions.forEachIndexed { index, m ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    editingMission = m
                                    missionCode = m.code
                                    missionTitle = m.title
                                    missionDesc = m.description
                                    missionCategory = m.category
                                    missionMetric = m.metricType
                                    missionTarget = m.targetValue.toString()
                                    missionMinRank = m.minRankTier
                                    missionMaxRank = m.maxRankTier
                                    missionRewardRp = m.rewardRp.toString()
                                    missionRewardTitle = m.rewardTitle
                                    missionRewardBadgeCode = m.rewardBadgeCode
                                    missionRewardBadgeUrl = m.rewardBadgeImageUrl
                                    missionStatus = m.status
                                    missionPublishAt = m.publishAt.orEmpty()
                                    missionExpiresAt = m.expiresAt.orEmpty()
                                }
                                .testTag("edit_mission_${m.id}")
                        ) {
                            Text(
                                text = "${m.title} (${m.category} • v${m.version})",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = appColors.textPrimary
                            )
                            Text(
                                text = "${m.description} • Target: ${m.targetValue} • +${m.rewardRp} RP • ${m.status}",
                                fontSize = 11.sp,
                                color = appColors.textSecondary
                            )
                        }
                        Switch(
                            checked = m.status.equals("PUBLISHED", ignoreCase = true),
                            onCheckedChange = { active ->
                                onSaveMission(
                                    m.copy(
                                        version = m.version + 1,
                                        status = if (active) "PUBLISHED" else "PAUSED"
                                    )
                                )
                            }
                        )
                    }
                    if (index < missions.lastIndex) {
                        HorizontalDivider(thickness = 0.5.dp, color = appColors.divider)
                    }
                }
            }
        }
    }
}

@Composable
private fun RankTierConfigInlineEditor(
    config: RankTierConfigDto,
    onSave: (RankTierConfigDto) -> Unit,
    onCancel: () -> Unit
) {
    val appColors = LocalAppColors.current
    var minRp by remember(config) { mutableStateOf(config.minRp.toString()) }
    var minVerifiedMatches by remember(config) { mutableStateOf(config.minVerifiedMatches.toString()) }
    var participationRp by remember(config) { mutableStateOf(config.participationRpBonus.toString()) }
    var winRp by remember(config) { mutableStateOf(config.winRpBonus.toString()) }
    var top10Rp by remember(config) { mutableStateOf(config.top10RpBonus.toString()) }
    var perKillRp by remember(config) { mutableStateOf(config.perKillRpBonus.toString()) }
    var maxKillCap by remember(config) { mutableStateOf(config.maxKillRpCap.toString()) }
    var allowDemotion by remember(config) { mutableStateOf(config.allowDemotion) }
    var demotionLoss by remember(config) { mutableStateOf(config.demotionLossRp.toString()) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .testTag("rank_tier_inline_editor"),
        shape = RoundedCornerShape(12.dp),
        color = appColors.cardElevated,
        border = BorderStroke(1.dp, appColors.primaryAction.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Configure ${config.formattedLabel} (${config.effectiveTierKey})",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = appColors.textPrimary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = minRp,
                    onValueChange = { minRp = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Min RP") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_tier_min_rp")
                )
                OutlinedTextField(
                    value = minVerifiedMatches,
                    onValueChange = { minVerifiedMatches = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Min Matches") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_tier_min_matches")
                )
                OutlinedTextField(
                    value = participationRp,
                    onValueChange = { participationRp = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Participation RP") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_tier_participation_rp")
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = winRp,
                    onValueChange = { winRp = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Win RP Bonus") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_tier_win_rp")
                )
                OutlinedTextField(
                    value = top10Rp,
                    onValueChange = { top10Rp = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Top-10 Bonus") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_tier_top10_rp")
                )
                OutlinedTextField(
                    value = perKillRp,
                    onValueChange = { perKillRp = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Per-Kill RP") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_tier_per_kill_rp")
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = maxKillCap,
                    onValueChange = { maxKillCap = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Max Kill Cap") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_tier_max_kill_cap")
                )
                OutlinedTextField(
                    value = demotionLoss,
                    onValueChange = { demotionLoss = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Demotion Loss") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_tier_demotion_loss")
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Demotion", fontSize = 11.sp, color = appColors.textSecondary)
                    Switch(
                        checked = allowDemotion,
                        onCheckedChange = { allowDemotion = it },
                        modifier = Modifier.testTag("switch_tier_allow_demotion")
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth()
            ) {
                TextButton(onClick = onCancel) {
                    Text("Cancel")
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        onSave(
                            config.copy(
                                tierKey = config.effectiveTierKey,
                                sortOrder = config.effectiveSortOrder,
                                minRp = minRp.toIntOrNull()?.coerceAtLeast(0) ?: config.minRp,
                                minVerifiedMatches = minVerifiedMatches.toIntOrNull()?.coerceAtLeast(0) ?: config.minVerifiedMatches,
                                participationRpBonus = participationRp.toIntOrNull()?.coerceAtLeast(0) ?: config.participationRpBonus,
                                winRpBonus = winRp.toIntOrNull()?.coerceAtLeast(0) ?: config.winRpBonus,
                                top10RpBonus = top10Rp.toIntOrNull()?.coerceAtLeast(0) ?: config.top10RpBonus,
                                perKillRpBonus = perKillRp.toIntOrNull()?.coerceAtLeast(0) ?: config.perKillRpBonus,
                                maxKillRpCap = maxKillCap.toIntOrNull()?.coerceAtLeast(0) ?: config.maxKillRpCap,
                                allowDemotion = allowDemotion,
                                demotionLossRp = demotionLoss.toIntOrNull()?.coerceAtLeast(0) ?: config.demotionLossRp
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = appColors.primaryAction),
                    modifier = Modifier.testTag("btn_save_tier_config")
                ) {
                    Text("Save Tier Config", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

