package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.remote.SupabaseConfig
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.RevoraIcons

/**
 * Phase 4 — Global Image Loading and Display Component.
 * Normalizes Supabase Storage URLs, enables memory + disk caching, shows a smooth
 * loading indicator while fetching, and renders a graceful fallback when blank or failed.
 */
@Composable
fun RevoraNetworkImage(
    rawUrlOrPath: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    allowLocalPreviewUri: Boolean = false,
    fallbackIcon: ImageVector = RevoraIcons.Banners,
    fallbackContent: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current
    val appColors = LocalAppColors.current

    val privateStorageRef = remember(rawUrlOrPath) {
        SupabaseConfig.parsePrivateStorageReference(rawUrlOrPath)
    }

    val resolvedUrl = remember(rawUrlOrPath, allowLocalPreviewUri, privateStorageRef) {
        val raw = rawUrlOrPath?.trim().orEmpty()
        when {
            allowLocalPreviewUri && SupabaseConfig.isLocalDeviceUri(raw) -> raw
            privateStorageRef != null -> SupabaseConfig.buildAuthenticatedStorageUrl(
                bucket = privateStorageRef.bucket,
                path = privateStorageRef.path
            )
            else -> SupabaseConfig.normalizeStoragePublicUrl(raw)
        }
    }

    val isAuthenticatedPrivateUrl = remember(resolvedUrl, privateStorageRef) {
        privateStorageRef != null || SupabaseConfig.isAuthenticatedStorageUrl(resolvedUrl)
    }

    val accessTokenState = androidx.compose.runtime.produceState(
        initialValue = if (isAuthenticatedPrivateUrl) {
            com.example.data.remote.SupabaseClientProvider.getCurrentAccessTokenOrNull()
        } else {
            null
        },
        key1 = isAuthenticatedPrivateUrl,
        key2 = resolvedUrl
    ) {
        if (isAuthenticatedPrivateUrl && value.isNullOrBlank()) {
            value = com.example.data.remote.SupabaseClientProvider.resolveAccessTokenAsync()
        }
    }

    if (resolvedUrl.isBlank()) {
        Box(
            modifier = modifier.background(appColors.cardElevated),
            contentAlignment = Alignment.Center
        ) {
            if (fallbackContent != null) {
                fallbackContent()
            } else {
                Icon(
                    imageVector = fallbackIcon,
                    contentDescription = contentDescription,
                    tint = appColors.primaryAction.copy(alpha = 0.65f),
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        return
    }

    val currentViewerUid = remember(isAuthenticatedPrivateUrl, accessTokenState.value) {
        if (isAuthenticatedPrivateUrl) {
            com.example.data.remote.SupabaseClientProvider.getCurrentUserIdOrNull().orEmpty()
        } else {
            ""
        }
    }

    val stableCacheKey = remember(resolvedUrl, isAuthenticatedPrivateUrl, currentViewerUid) {
        val baseKey = SupabaseConfig.extractStableImageCacheKey(resolvedUrl)
        if (isAuthenticatedPrivateUrl && baseKey.isNotBlank() && currentViewerUid.isNotBlank()) {
            "$baseKey#uid=$currentViewerUid"
        } else {
            baseKey
        }
    }

    val imageRequest = remember(context, resolvedUrl, stableCacheKey, isAuthenticatedPrivateUrl, accessTokenState.value) {
        ImageRequest.Builder(context)
            .data(resolvedUrl)
            .apply {
                if (stableCacheKey.isNotBlank()) {
                    memoryCacheKey(stableCacheKey)
                    diskCacheKey(stableCacheKey)
                }
                if (isAuthenticatedPrivateUrl) {
                    val anonKey = SupabaseConfig.supabaseAnonKey
                    if (anonKey.isNotBlank()) {
                        addHeader("apikey", anonKey)
                    }
                    val token = accessTokenState.value
                        ?: com.example.data.remote.SupabaseClientProvider.getCurrentAccessTokenOrNull()
                    if (!token.isNullOrBlank()) {
                        addHeader("Authorization", "Bearer $token")
                    }
                }
            }
            .listener(
                onError = { request, result ->
                    android.util.Log.w(
                        "RevoraNetworkImage",
                        "Failed to load image [url=${SupabaseConfig.maskSignedUrl(request.data.toString())}, isPrivate=$isAuthenticatedPrivateUrl]: ${result.throwable.message}"
                    )
                }
            )
            .crossfade(true)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .build()
    }

    SubcomposeAsyncImage(
        model = imageRequest,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier
    ) {
        when (painter.state) {
            is AsyncImagePainter.State.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(appColors.cardElevated),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = appColors.primaryAction,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            is AsyncImagePainter.State.Error,
            is AsyncImagePainter.State.Empty -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(appColors.cardElevated),
                    contentAlignment = Alignment.Center
                ) {
                    if (fallbackContent != null) {
                        fallbackContent()
                    } else {
                        Icon(
                            imageVector = fallbackIcon,
                            contentDescription = contentDescription,
                            tint = appColors.primaryAction.copy(alpha = 0.65f),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
            is AsyncImagePainter.State.Success -> {
                SubcomposeAsyncImageContent(modifier = Modifier.fillMaxSize())
            }
        }
    }
}

/**
 * Displays a real player DP / profile picture when available, with automatic lookup
 * from [SupabaseConfig.getUserAvatar] and clean monogram fallback only when no DP exists.
 */
@Composable
fun RevoraAvatarImage(
    rawAvatarUrl: String?,
    ignOrName: String,
    userId: String? = null,
    sizeDp: Dp = 44.dp,
    fontSize: TextUnit = 14.sp,
    borderColor: Color? = null,
    showOnlineIndicator: Boolean = true,
    isOnlineOverride: Boolean? = null,
    modifier: Modifier = Modifier
) {
    val appColors = LocalAppColors.current
    val effectiveBorder = borderColor ?: appColors.primaryAction.copy(alpha = 0.55f)
    val avatarVersionState = SupabaseConfig.avatarCacheVersion.collectAsState()
    val presenceVersionState = SupabaseConfig.presenceVersion.collectAsState()

    val resolvedAvatarUrl = remember(rawAvatarUrl, userId, ignOrName, avatarVersionState.value) {
        SupabaseConfig.getUserAvatar(userId = userId, ign = ignOrName, directUrl = rawAvatarUrl)
    }
    val isUserOnline = remember(userId, ignOrName, isOnlineOverride, presenceVersionState.value) {
        isOnlineOverride ?: SupabaseConfig.isUserOnline(userId = userId, ign = ignOrName)
    }
    val initials = remember(ignOrName) {
        ignOrName.trim().take(2).ifBlank { "RV" }.uppercase()
    }

    Box(
        modifier = modifier.size(sizeDp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(appColors.primaryAction.copy(alpha = 0.12f))
                .border(1.dp, effectiveBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (resolvedAvatarUrl.isNotBlank()) {
                RevoraNetworkImage(
                    rawUrlOrPath = resolvedAvatarUrl,
                    contentDescription = "$ignOrName Avatar",
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop,
                    fallbackContent = {
                        Text(
                            text = initials,
                            fontWeight = FontWeight.Black,
                            color = appColors.primaryAction,
                            fontSize = fontSize
                        )
                    }
                )
            } else {
                Text(
                    text = initials,
                    fontWeight = FontWeight.Black,
                    color = appColors.primaryAction,
                    fontSize = fontSize
                )
            }
        }
        // Subtle green online dot ONLY when user is genuinely online; no indicator when offline
        if (showOnlineIndicator && isUserOnline) {
            val dotSize = (sizeDp.value * 0.25f).coerceIn(8f, 13f).dp
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(Color(0xFF22C55E))
                    .border(1.5.dp, appColors.surfacePrimary, CircleShape)
            )
        }
    }
}

/**
 * Displays a real uploaded Squad / Team Logo when available, with automatic lookup
 * from [SupabaseConfig.getTeamLogo] and clean clan tag fallback when no logo is uploaded.
 */
@Composable
fun RevoraTeamLogoImage(
    rawLogoUrl: String?,
    teamName: String,
    teamTag: String,
    teamId: String? = null,
    sizeDp: Dp = 46.dp,
    shape: Shape = RoundedCornerShape(10.dp),
    modifier: Modifier = Modifier
) {
    val appColors = LocalAppColors.current
    val logoVersionState = SupabaseConfig.teamLogoCacheVersion.collectAsState()
    val resolvedLogoUrl = remember(rawLogoUrl, teamId, teamName, logoVersionState.value) {
        SupabaseConfig.getTeamLogo(teamId = teamId, teamName = teamName, directUrl = rawLogoUrl)
    }
    val fallbackTag = remember(teamTag, teamName) {
        teamTag.trim().take(3).ifBlank { teamName.trim().take(2).ifBlank { "SQ" } }.uppercase()
    }

    Box(
        modifier = modifier
            .size(sizeDp)
            .clip(shape)
            .background(appColors.primaryAction.copy(alpha = 0.12f))
            .border(1.dp, appColors.primaryAction.copy(alpha = 0.45f), shape),
        contentAlignment = Alignment.Center
    ) {
        if (resolvedLogoUrl.isNotBlank()) {
            RevoraNetworkImage(
                rawUrlOrPath = resolvedLogoUrl,
                contentDescription = "$teamName Logo",
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape),
                contentScale = ContentScale.Crop,
                fallbackContent = {
                    Text(
                        text = fallbackTag,
                        fontWeight = FontWeight.Black,
                        color = appColors.primaryAction,
                        fontSize = 12.sp
                    )
                }
            )
        } else {
            Text(
                text = fallbackTag,
                fontWeight = FontWeight.Black,
                color = appColors.primaryAction,
                fontSize = 12.sp
            )
        }
    }
}
