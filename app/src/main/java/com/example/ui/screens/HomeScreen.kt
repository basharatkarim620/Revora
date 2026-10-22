package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.ui.components.RevoraLogoMark
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.Token
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.TournamentEntity
import com.example.data.local.UserEntity
import com.example.ui.components.TournamentCard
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
fun HomeScreen(viewModel: ArenaXViewModel) {
    val currentUser by viewModel.currentUser.collectAsState()
    val allTournaments by viewModel.allTournaments.collectAsState()
    val userRegistrations by viewModel.userRegistrations.collectAsState()
    val allResults by viewModel.allResults.collectAsState()
    val teamMembers by viewModel.currentTeamMembers.collectAsState()
    val walletAccount by viewModel.walletAccount.collectAsState()
    val walletLedger by viewModel.walletLedger.collectAsState()
    val allHomeBanners by viewModel.allHomeBanners.collectAsState()

    val joinedTournamentIds = userRegistrations.map { it.tournamentId }.toSet()
    val featuredTournament = allTournaments.firstOrNull { it.status == "REGISTRATION_OPEN" }
        ?: allTournaments.firstOrNull()

    val activeBanners = allHomeBanners.filter { it.isActive }.sortedBy { it.displayOrder }
    val context = androidx.compose.ui.platform.LocalContext.current

    val appColors = com.example.ui.theme.LocalAppColors.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(appColors.background)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            HomeBannerCarousel(
                banners = activeBanners,
                tournaments = allTournaments,
                onBannerClick = { banner ->
                    when (banner.destinationType) {
                        "WALLET" -> {
                            viewModel.selectTab(2)
                        }
                        "WHATSAPP", "TELEGRAM", "YOUTUBE", "INSTAGRAM", "HTTPS", "URL" -> {
                            val rawUrl = banner.destinationValue.trim()
                            val normalizedUrl = if (
                                rawUrl.startsWith("http://", ignoreCase = true) ||
                                rawUrl.startsWith("https://", ignoreCase = true)
                            ) rawUrl else "https://$rawUrl"
                            val parsedUri = runCatching { android.net.Uri.parse(normalizedUrl) }.getOrNull()
                            if (parsedUri != null && (parsedUri.scheme == "https" || parsedUri.scheme == "http") && !parsedUri.host.isNullOrBlank()) {
                                runCatching {
                                    val intent = android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        parsedUri
                                    )
                                    context.startActivity(intent)
                                }
                            }
                        }
                        "TOURNAMENT" -> {
                            val targetId = banner.destinationValue
                            val matchedTour = allTournaments.firstOrNull { it.id == targetId }
                            if (matchedTour != null) {
                                viewModel.selectedTournamentForDetail.value = matchedTour
                            } else {
                                viewModel.selectTab(1)
                            }
                        }
                        else -> {
                            viewModel.selectTab(1)
                        }
                    }
                },
                onFallbackTournamentClick = { tour ->
                    if (tour != null) {
                        viewModel.selectedTournamentForDetail.value = tour
                    } else {
                        viewModel.selectTab(1)
                    }
                }
            )
        }


        // A2. FEATURED TOURNAMENT HERO BANNER
        featuredTournament?.let { featured ->
            item {
                SectionHeader(
                    title = "FEATURED TOURNAMENT",
                    badge = "OFFICIAL SCRIMS",
                    badgeColor = FireOrange
                )
                Spacer(modifier = Modifier.height(8.dp))
                FeaturedTournamentBanner(
                    tournament = featured,
                    isJoined = joinedTournamentIds.contains(featured.id),
                    onCardClick = { viewModel.selectedTournamentForDetail.value = featured },
                    onJoinClick = { viewModel.tournamentToJoin.value = featured }
                )
            }
        }

        // D. MY TOURNAMENTS (QUICK ACCESS TO ROOM)
        val myActiveTournaments = allTournaments.filter { joinedTournamentIds.contains(it.id) }
        if (myActiveTournaments.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "MY JOINED MATCHES",
                    badge = "${myActiveTournaments.size} ACTIVE",
                    badgeColor = NeonGreen
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            items(myActiveTournaments) { myTour ->
                val myReg = userRegistrations.firstOrNull { it.tournamentId == myTour.id }
                MyJoinedMatchCard(
                    tournament = myTour,
                    slotNumber = myReg?.slotNumber ?: 1,
                    onOpenRoom = { viewModel.openRoomAccess(myTour) }
                )
            }
        }

        // B. REGISTRATION OPEN TOURNAMENTS
        val openTournaments = allTournaments.filter { it.status == "REGISTRATION_OPEN" && it.id != featuredTournament?.id }
        if (openTournaments.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader(
                        title = "REGISTRATION OPEN",
                        badge = "${openTournaments.size} EVENTS",
                        badgeColor = ElectricCyan
                    )
                    Text(
                        text = "VIEW ALL",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = FireOrange
                        ),
                        modifier = Modifier
                            .clickable { viewModel.selectTab(1) }
                            .padding(4.dp)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            items(openTournaments.take(3)) { tournament ->
                TournamentCard(
                    tournament = tournament,
                    isJoined = joinedTournamentIds.contains(tournament.id),
                    onCardClick = { viewModel.selectedTournamentForDetail.value = tournament },
                    onJoinClick = { viewModel.tournamentToJoin.value = tournament }
                )
            }
        }

        if (allTournaments.isEmpty()) {
            item {
                SectionHeader(
                    title = "TOURNAMENT LOBBY",
                    badge = "OFFICIAL",
                    badgeColor = FireOrange
                )
                Spacer(modifier = Modifier.height(8.dp))
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("card_no_tournaments_home"),
                    colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
                    border = BorderStroke(1.dp, appColors.border),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        RevoraLogoMark(sizeDp = 44)
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "No Tournaments Currently Scheduled",
                            fontWeight = FontWeight.Bold,
                            color = appColors.textPrimary,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "New verified scrims and custom tournaments will appear here once published. You can also host a custom room with your squad.",
                            color = appColors.textSecondary,
                            fontSize = 11.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { viewModel.selectTab(1) },
                            colors = ButtonDefaults.buttonColors(containerColor = appColors.card),
                            border = BorderStroke(1.dp, FireOrange),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("EXPLORE ALL TOURNAMENTS", color = FireOrange, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }
                }
            }
        }



        // E. RECENT TOURNAMENT RESULTS (BOOYAH CHAMPIONS)
        if (allResults.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "RECENT RESULTS & BOOYAH!",
                    badge = "STANDINGS",
                    badgeColor = BooyahGold
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(allResults.take(4)) { result ->
                        ResultBadgeCard(result)
                    }
                }
            }
        }

        // H. HELP & SUPPORT CALLOUT
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.openSupportDesk() },
                colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
                border = androidx.compose.foundation.BorderStroke(1.dp, appColors.border)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.HeadsetMic,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Need Help or Rule Clarification?",
                                fontWeight = FontWeight.Bold,
                                color = appColors.textPrimary
                            )
                            Text(
                                text = "Chat directly with Revora tournament officials",
                                style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary)
                            )
                        }
                    }
                    Icon(imageVector = Icons.Default.ChevronRight, contentDescription = null, tint = appColors.textTertiary)
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SectionHeader(title: String, badge: String, badgeColor: Color) {
    val appColors = com.example.ui.theme.LocalAppColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp,
                color = appColors.textPrimary
            )
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(badgeColor.copy(alpha = 0.2f))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = badgeColor,
                    fontSize = 9.sp
                )
            )
        }
    }
}


@Composable
private fun FeaturedTournamentBanner(
    tournament: TournamentEntity,
    isJoined: Boolean,
    onCardClick: () -> Unit,
    onJoinClick: () -> Unit
) {
    val appColors = com.example.ui.theme.LocalAppColors.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCardClick() }
            .testTag("featured_banner_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = appColors.card),
        border = androidx.compose.foundation.BorderStroke(1.dp, FireOrange.copy(alpha = 0.6f))
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
            ) {
                if (tournament.bannerUrl.isNotBlank()) {
                    coil.compose.AsyncImage(
                        model = tournament.bannerUrl,
                        contentDescription = tournament.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_banner),
                        contentDescription = tournament.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                // Scrim
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, VoidBlack.copy(alpha = 0.9f))
                            )
                        )
                )

                // Top badges
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(FireOrange)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "${tournament.mode} • ${tournament.mapName.uppercase()}",
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            fontSize = 10.sp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(VoidBlack.copy(alpha = 0.8f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (tournament.entryFee == 0.0) "FREE ENTRY" else "ENTRY: ₹${tournament.entryFee.toInt()}",
                            fontWeight = FontWeight.Bold,
                            color = if (tournament.entryFee == 0.0) NeonGreen else ElectricCyan,
                            fontSize = 10.sp
                        )
                    }
                }
            }

            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = tournament.name,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Black,
                        color = appColors.textPrimary
                    )
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "PRIZE POOL",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = appColors.textTertiary,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = "₹${tournament.prizePool.toInt()}",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Black,
                                color = FireOrange
                            )
                        )
                    }

                    if (isJoined) {
                        OutlinedButton(
                            onClick = onCardClick,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonGreen),
                            border = androidx.compose.foundation.BorderStroke(1.dp, NeonGreen)
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ROOM CREDENTIALS", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(
                            onClick = onJoinClick,
                            colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                            modifier = Modifier.testTag("btn_featured_join")
                        ) {
                            Text("JOIN NOW", fontWeight = FontWeight.Black, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MyJoinedMatchCard(
    tournament: TournamentEntity,
    slotNumber: Int,
    onOpenRoom: () -> Unit
) {
    val appColors = com.example.ui.theme.LocalAppColors.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenRoom() }
            .testTag("my_joined_match_${tournament.id}"),
        colors = CardDefaults.cardColors(containerColor = appColors.cardElevated),
        border = androidx.compose.foundation.BorderStroke(1.dp, NeonGreen.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(NeonGreen)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "SLOT #$slotNumber",
                            fontWeight = FontWeight.Black,
                            color = VoidBlack,
                            fontSize = 10.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = tournament.mode,
                        fontWeight = FontWeight.Bold,
                        color = ElectricCyan,
                        fontSize = 11.sp
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = tournament.name,
                    fontWeight = FontWeight.Bold,
                    color = appColors.textPrimary,
                    style = MaterialTheme.typography.titleSmall
                )
            }

            Button(
                onClick = onOpenRoom,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (tournament.roomReleased) NeonGreen else appColors.card
                ),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.testTag("btn_open_room_${tournament.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.Key,
                    contentDescription = null,
                    tint = if (tournament.roomReleased) VoidBlack else ElectricCyan,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (tournament.roomReleased) "GET ROOM" else "ROOM PENDING",
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = if (tournament.roomReleased) VoidBlack else ElectricCyan
                )
            }
        }
    }
}

@Composable
private fun ResultBadgeCard(result: com.example.data.local.TournamentResultEntity) {
    val appColors = com.example.ui.theme.LocalAppColors.current
    Card(
        modifier = Modifier.width(180.dp),
        colors = CardDefaults.cardColors(containerColor = appColors.card),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (result.isBooyah) BooyahGold else appColors.border)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (result.isBooyah) "#1 BOOYAH!" else "#${result.rank}",
                    fontWeight = FontWeight.Black,
                    color = if (result.isBooyah) BooyahGold else appColors.textSecondary,
                    fontSize = 12.sp
                )
                if (result.prizeWon > 0) {
                    Text(
                        text = "₹${result.prizeWon.toInt()}",
                        fontWeight = FontWeight.Bold,
                        color = NeonGreen,
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = result.teamOrPlayerName,
                fontWeight = FontWeight.Bold,
                color = appColors.textPrimary,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "${result.kills} Kills • ${result.totalPoints} Pts",
                style = MaterialTheme.typography.bodySmall.copy(color = appColors.textSecondary, fontSize = 11.sp)
            )
        }
    }
}

@Composable
private fun HomeBannerCarousel(
    banners: List<com.example.data.local.HomeBannerEntity>,
    tournaments: List<TournamentEntity>,
    onBannerClick: (com.example.data.local.HomeBannerEntity) -> Unit,
    onFallbackTournamentClick: (TournamentEntity?) -> Unit
) {
    val appColors = com.example.ui.theme.LocalAppColors.current
    if (banners.isEmpty()) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(128.dp)
                .testTag("home_banner_carousel_empty"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = appColors.card),
            border = BorderStroke(1.dp, appColors.border)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(appColors.surface)
                            .border(1.dp, appColors.border, RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "ANNOUNCEMENT BOARD",
                            color = appColors.textSecondary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                    Text(
                        text = "Revora Esports Official Lobby",
                        color = appColors.textPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "No promotional banners are currently active. Browse verified tournaments below.",
                        color = appColors.textSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        }
        return
    }

    val displayBanners = banners

    val pagerState = androidx.compose.foundation.pager.rememberPagerState(
        pageCount = { displayBanners.size }
    )
    val isDragged by pagerState.interactionSource.collectIsDraggedAsState()

    androidx.compose.runtime.LaunchedEffect(displayBanners.size, isDragged) {
        if (displayBanners.size > 1 && !isDragged) {
            while (true) {
                kotlinx.coroutines.delay(4500L)
                val nextPage = (pagerState.currentPage + 1) % displayBanners.size
                runCatching { pagerState.animateScrollToPage(nextPage) }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_banner_carousel")
    ) {
        androidx.compose.foundation.pager.HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth(),
            pageSpacing = 12.dp
        ) { page ->
            val banner = displayBanners[page]
            val destType = banner.destinationType
            val badgeText = when (destType) {
                "WHATSAPP" -> "WHATSAPP GROUP"
                "TELEGRAM" -> "TELEGRAM CHANNEL"
                "YOUTUBE" -> "YOUTUBE LIVE"
                "HTTPS" -> "EXTERNAL LINK"
                "TOURNAMENT" -> "FEATURED TOURNAMENT"
                else -> "REVORA OFFICIAL"
            }
            val badgeColor = when (destType) {
                "WHATSAPP" -> NeonGreen
                "TELEGRAM" -> ElectricCyan
                "YOUTUBE" -> CrimsonRed
                "HTTPS" -> FlameYellow
                else -> FireOrange
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clickable {
                        if (banners.isNotEmpty()) {
                            onBannerClick(banner)
                        } else {
                            val tour = tournaments.firstOrNull { it.id == banner.targetTournamentId }
                            onFallbackTournamentClick(tour)
                        }
                    }
                    .testTag("home_banner_slide_$page"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = CardDark),
                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.6f))
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (banner.imageUrl.isNotBlank()) {
                        coil.compose.AsyncImage(
                            model = banner.imageUrl,
                            contentDescription = banner.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Image(
                            painter = painterResource(id = R.drawable.img_hero_banner),
                            contentDescription = banner.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        VoidBlack.copy(alpha = 0.25f),
                                        VoidBlack.copy(alpha = 0.92f)
                                    )
                                )
                            )
                    )

                    // Top destination & fee pills
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(badgeColor)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = badgeText,
                                fontWeight = FontWeight.Black,
                                color = VoidBlack,
                                fontSize = 10.sp
                            )
                        }

                        if (banner.prizePoolAc > 0 || banner.entryFeeAc > 0) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(VoidBlack.copy(alpha = 0.85f))
                                    .border(1.dp, BooyahGold.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = buildString {
                                        if (banner.prizePoolAc > 0) append("PRIZE: ${banner.prizePoolAc} AC")
                                        if (banner.prizePoolAc > 0 && banner.entryFeeAc > 0) append(" • ")
                                        if (banner.entryFeeAc > 0) append("ENTRY: ${banner.entryFeeAc} AC")
                                    },
                                    fontWeight = FontWeight.Bold,
                                    color = BooyahGold,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }

                    // Bottom title, subtitle & CTA
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomStart)
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = banner.title,
                                fontWeight = FontWeight.Black,
                                color = TextPrimary,
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            if (banner.subtitle.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = banner.subtitle,
                                    color = TextSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(badgeColor.copy(alpha = 0.2f))
                                .border(1.dp, badgeColor, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = when (destType) {
                                    "WHATSAPP" -> "JOIN CHAT"
                                    "TELEGRAM" -> "OPEN TG"
                                    "YOUTUBE" -> "WATCH"
                                    "HTTPS" -> "OPEN"
                                    else -> "VIEW"
                                },
                                fontWeight = FontWeight.Black,
                                color = badgeColor,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }

        if (displayBanners.size > 1) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(displayBanners.size) { index ->
                    val isSelected = pagerState.currentPage == index
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .height(6.dp)
                            .width(if (isSelected) 20.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) FireOrange else appColors.border)
                    )
                }
            }
        }
    }
}
