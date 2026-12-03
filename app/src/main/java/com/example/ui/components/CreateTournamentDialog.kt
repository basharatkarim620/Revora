package com.example.ui.components

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.TournamentEntity
import com.example.data.local.TournamentMatchEntity
import com.example.ui.theme.BooyahGold
import com.example.ui.theme.CrimsonRed
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.StatusSuccess
import com.example.util.DateTimeUtils
import com.example.util.TournamentRewardConfig
import java.util.Calendar
import java.util.TimeZone
import java.util.UUID

class DraftMatchState(
    val id: String = UUID.randomUUID().toString(),
    matchNumber: Int,
    roundNumber: Int = 1,
    name: String,
    mapName: String,
    startTimeMillis: Long,
    durationMinutes: Int = 30,
    notes: String = "",
    stageName: String = "QUALIFIERS",
    overridePerKill: Boolean = false,
    matchPerKillReward: Double = 0.0
) {
    var matchNumber by mutableIntStateOf(matchNumber)
    var roundNumber by mutableIntStateOf(roundNumber)
    var name by mutableStateOf(name)
    var mapName by mutableStateOf(mapName)
    var startTimeMillis by mutableLongStateOf(startTimeMillis)
    var durationMinutes by mutableIntStateOf(durationMinutes)
    var notes by mutableStateOf(notes)
    var stageName by mutableStateOf(stageName)
    var overridePerKill by mutableStateOf(overridePerKill)
    var matchPerKillReward by mutableStateOf(matchPerKillReward)
}

fun showDateTimePickerIST(
    context: Context,
    initialMillis: Long,
    onDateTimeSelected: (Long) -> Unit
) {
    val istZone = TimeZone.getTimeZone("Asia/Kolkata")
    val cal = Calendar.getInstance(istZone).apply {
        timeInMillis = if (initialMillis > 0L) initialMillis else System.currentTimeMillis()
    }
    DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            TimePickerDialog(
                context,
                { _, hourOfDay, minute ->
                    val pickedCal = Calendar.getInstance(istZone).apply {
                        set(Calendar.YEAR, year)
                        set(Calendar.MONTH, month)
                        set(Calendar.DAY_OF_MONTH, dayOfMonth)
                        set(Calendar.HOUR_OF_DAY, hourOfDay)
                        set(Calendar.MINUTE, minute)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    onDateTimeSelected(pickedCal.timeInMillis)
                },
                cal.get(Calendar.HOUR_OF_DAY),
                cal.get(Calendar.MINUTE),
                false
            ).show()
        },
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH),
        cal.get(Calendar.DAY_OF_MONTH)
    ).show()
}

data class PlacementRewardDraft(
    val rank: Int,
    var amountAcStr: String
)

/**
 * Helper describing mode-specific configuration presets for all 14 official Revora match modes.
 */
data class ModeSpecificPreset(
    val canonicalMode: String,
    val defaultTeamSize: Int,
    val defaultMaxSlots: Int,
    val defaultMap: String,
    val defaultRoundCount: String,
    val headShotOnly: Boolean,
    val unlimitedAmmo: Boolean,
    val gunAttributesOff: Boolean,
    val characterSkillsOn: Boolean,
    val revivalEnabled: Boolean,
    val restrictedWeapon: String,
    val summaryLabel: String
)

fun getPresetForMatchMode(mode: String): ModeSpecificPreset {
    val norm = mode.trim().uppercase()
    return when {
        norm.contains("BR SOLO") || norm == "SOLO" -> ModeSpecificPreset(
            canonicalMode = "BR Solo",
            defaultTeamSize = 1,
            defaultMaxSlots = 48,
            defaultMap = "Prime Arena",
            defaultRoundCount = "1 Battle Royale Drop",
            headShotOnly = false,
            unlimitedAmmo = false,
            gunAttributesOff = true,
            characterSkillsOn = true,
            revivalEnabled = false,
            restrictedWeapon = "All Standard BR Weapons",
            summaryLabel = "Battle Royale Solo • 48 Players • Gun Attributes OFF"
        )
        norm.contains("BR DUO") || norm == "DUO" -> ModeSpecificPreset(
            canonicalMode = "BR Duo",
            defaultTeamSize = 2,
            defaultMaxSlots = 24,
            defaultMap = "Prime Arena",
            defaultRoundCount = "1 Battle Royale Drop",
            headShotOnly = false,
            unlimitedAmmo = false,
            gunAttributesOff = true,
            characterSkillsOn = true,
            revivalEnabled = true,
            restrictedWeapon = "All Standard BR Weapons",
            summaryLabel = "Battle Royale Duo • 24 Teams • Revival Points ON"
        )
        norm.contains("CS SOLO") || norm.contains("CS 1V1") -> ModeSpecificPreset(
            canonicalMode = if (norm.contains("SOLO")) "CS Solo" else "CS 1v1",
            defaultTeamSize = 1,
            defaultMaxSlots = 2,
            defaultMap = "Prime Arena",
            defaultRoundCount = "7 Rounds (First to 4)",
            headShotOnly = false,
            unlimitedAmmo = true,
            gunAttributesOff = true,
            characterSkillsOn = false,
            revivalEnabled = false,
            restrictedWeapon = "Tactical Arena Store",
            summaryLabel = "${if (norm.contains("SOLO")) "CS Solo" else "CS 1v1"} • Unlimited Tactical • 7 Rounds"
        )
        norm.contains("CS DUO") || norm.contains("CS 2V2") -> ModeSpecificPreset(
            canonicalMode = if (norm.contains("DUO")) "CS Duo" else "CS 2v2",
            defaultTeamSize = 2,
            defaultMaxSlots = 4,
            defaultMap = "Prime Arena",
            defaultRoundCount = "7 Rounds (First to 4)",
            headShotOnly = false,
            unlimitedAmmo = true,
            gunAttributesOff = true,
            characterSkillsOn = false,
            revivalEnabled = false,
            restrictedWeapon = "Tactical Arena Store",
            summaryLabel = "${if (norm.contains("DUO")) "CS Duo" else "CS 2v2"} • Unlimited Tactical • 7 Rounds"
        )
        norm.contains("CS SQUAD") || norm.contains("CS 4V4") || norm.contains("CS MATCH") -> ModeSpecificPreset(
            canonicalMode = when {
                norm.contains("SQUAD") -> "CS Squad"
                norm.contains("CS MATCH") -> "CS Match"
                else -> "CS 4v4"
            },
            defaultTeamSize = 4,
            defaultMaxSlots = 8,
            defaultMap = "Prime Arena",
            defaultRoundCount = "7 Rounds (First to 4)",
            headShotOnly = false,
            unlimitedAmmo = true,
            gunAttributesOff = true,
            characterSkillsOn = true,
            revivalEnabled = false,
            restrictedWeapon = "Tactical Squad Competitive Store",
            summaryLabel = "Tactical Squad • Unlimited Tactical • Competitive Store"
        )
        norm.contains("CS 1 TAP") -> ModeSpecificPreset(
            canonicalMode = "CS 1 Tap",
            defaultTeamSize = 1,
            defaultMaxSlots = 2,
            defaultMap = "Prime Arena",
            defaultRoundCount = "7 Rounds (First to 4)",
            headShotOnly = true,
            unlimitedAmmo = true,
            gunAttributesOff = true,
            characterSkillsOn = false,
            revivalEnabled = false,
            restrictedWeapon = "Precision Marksman / One-Tap Loadout",
            summaryLabel = "CS 1 Tap • Strict Headshot Only • Unlimited Tactical"
        )
        norm.contains("LONE WOLF HEADSHOT") -> ModeSpecificPreset(
            canonicalMode = "Lone Wolf Headshot",
            defaultTeamSize = 1,
            defaultMaxSlots = 2,
            defaultMap = "Iron Cage",
            defaultRoundCount = "9 Rounds (First to 5)",
            headShotOnly = true,
            unlimitedAmmo = true,
            gunAttributesOff = true,
            characterSkillsOn = false,
            revivalEnabled = false,
            restrictedWeapon = "One-Tap Weapons Only",
            summaryLabel = "Lone Wolf Headshot • Iron Cage • Headshot Only"
        )
        norm.contains("LONE WOLF 2V2") || norm.contains("LONE WOLF DUOS") -> ModeSpecificPreset(
            canonicalMode = if (norm.contains("DUOS")) "Lone Wolf Duos" else "Lone Wolf 2v2",
            defaultTeamSize = 2,
            defaultMaxSlots = 4,
            defaultMap = "Iron Cage",
            defaultRoundCount = "9 Rounds (First to 5)",
            headShotOnly = false,
            unlimitedAmmo = true,
            gunAttributesOff = true,
            characterSkillsOn = false,
            revivalEnabled = false,
            restrictedWeapon = "Dual Player Weapon Selection",
            summaryLabel = "Lone Wolf 2v2 • Iron Cage • 9 Rounds"
        )
        norm.contains("LONE WOLF") -> ModeSpecificPreset(
            canonicalMode = "Lone Wolf 1v1",
            defaultTeamSize = 1,
            defaultMaxSlots = 2,
            defaultMap = "Iron Cage",
            defaultRoundCount = "9 Rounds (First to 5)",
            headShotOnly = false,
            unlimitedAmmo = true,
            gunAttributesOff = true,
            characterSkillsOn = false,
            revivalEnabled = false,
            restrictedWeapon = "Open Weapon Selection",
            summaryLabel = "Lone Wolf 1v1 • Iron Cage • 9 Rounds"
        )
        norm.contains("ONLY UMP") -> ModeSpecificPreset(
            canonicalMode = "Only UMP",
            defaultTeamSize = 1,
            defaultMaxSlots = 12,
            defaultMap = "Prime Arena",
            defaultRoundCount = "7 Rounds (First to 4)",
            headShotOnly = false,
            unlimitedAmmo = true,
            gunAttributesOff = true,
            characterSkillsOn = false,
            revivalEnabled = false,
            restrictedWeapon = "UMP SMG Only + Level 3 Vest",
            summaryLabel = "Only UMP • SMG Restriction • Unlimited Tactical"
        )
        norm.contains("FREE MATCH") -> ModeSpecificPreset(
            canonicalMode = "Free Match",
            defaultTeamSize = 4,
            defaultMaxSlots = 12,
            defaultMap = "Prime Arena",
            defaultRoundCount = "1 Community Drop",
            headShotOnly = false,
            unlimitedAmmo = false,
            gunAttributesOff = true,
            characterSkillsOn = true,
            revivalEnabled = true,
            restrictedWeapon = "Standard Competitive Rules",
            summaryLabel = "Free Entry Community Match • Sponsored Rewards"
        )
        else -> ModeSpecificPreset(
            canonicalMode = "BR Squad",
            defaultTeamSize = 4,
            defaultMaxSlots = 12,
            defaultMap = "Prime Arena",
            defaultRoundCount = "Multiple Match Series",
            headShotOnly = false,
            unlimitedAmmo = false,
            gunAttributesOff = true,
            characterSkillsOn = true,
            revivalEnabled = true,
            restrictedWeapon = "All Standard BR Weapons",
            summaryLabel = "Battle Royale Squad • 12 Teams (48 Players) • Official Points Table"
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateTournamentDialog(
    onDismiss: () -> Unit,
    isUploadingImage: Boolean = false,
    isSubmitting: Boolean = false,
    onUploadBannerImage: (Context, Uri, (String) -> Unit) -> Unit = { _, uri, cb -> cb(uri.toString()) },
    onCreate: (TournamentEntity, List<TournamentMatchEntity>) -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val now = remember { System.currentTimeMillis() }
    val hour = 3600_000L

    // Stable dialog-session tournament UUID so retries after network timeouts reuse the exact same idempotency ID
    val draftTournamentId = rememberSaveable { UUID.randomUUID().toString() }
    var localSubmitting by remember { mutableStateOf(false) }
    LaunchedEffect(isSubmitting) {
        if (!isSubmitting) {
            localSubmitting = false
        }
    }
    val effectiveSubmitting = isSubmitting || localSubmitting

    // 7 main wizard steps (0..6) to preserve exact compatibility with automated tests while covering all 10 configuration areas
    var currentSection by remember { mutableIntStateOf(0) }
    val sectionTitles = listOf(
        "1. Basic & Mode",
        "2. Entry, Slots & Timing",
        "3. Match Schedule & Stages",
        "4. Scoring & Prizes",
        "5. Room Config",
        "6. Rules & Eligibility",
        "7. Review & Publish"
    )

    val allMatchModes = remember {
        listOf(
            "BR Solo", "BR Duo", "BR Squad",
            "CS Solo", "CS Duo", "CS Squad",
            "CS 4v4", "CS 2v2", "CS 1v1", "CS 1 Tap", "CS Match",
            "Lone Wolf 1v1", "Lone Wolf 2v2", "Lone Wolf Duos", "Lone Wolf Headshot",
            "Only UMP", "Free Match"
        )
    }

    // Area 1: Basic Information + Thumbnail Banner
    var name by remember { mutableStateOf("Revora National Scrims") }
    var description by remember { mutableStateOf("Competitive custom battle royale tournament with verified points tally.") }
    var gameName by remember { mutableStateOf("Revora Esports") }
    var mode by remember { mutableStateOf("SQUAD") }
    var tournamentType by remember { mutableStateOf("Standard Tournament") }
    var defaultMap by remember { mutableStateOf("Prime Arena") }
    var format by remember { mutableStateOf("Battle Royale — Official Points Table") }
    var bannerUrl by remember { mutableStateOf("") }

    // Area 4: Mode-Specific Settings (dynamic per mode)
    var roundCountConfig by remember { mutableStateOf("Multiple Match Series") }
    var headShotOnlyRule by remember { mutableStateOf(false) }
    var unlimitedAmmoRule by remember { mutableStateOf(false) }
    var gunAttributesOffRule by remember { mutableStateOf(true) }
    var characterSkillsOnRule by remember { mutableStateOf(true) }
    var revivalSystemOnRule by remember { mutableStateOf(true) }
    var weaponRestrictionRule by remember { mutableStateOf("All Standard BR Weapons") }

    val thumbnailPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            onUploadBannerImage(context, uri) { uploadedUrl ->
                if (uploadedUrl.isNotBlank()) {
                    bannerUrl = uploadedUrl
                }
            }
        }
    }

    // Area 2 & Area 5: Entry, Timing, Slots & Participants
    var entryFeeStr by remember { mutableStateOf("50") }
    var maxSlotsStr by remember { mutableStateOf("12") }
    var teamSizeInt by remember { mutableIntStateOf(4) }
    var minPlayersStr by remember { mutableStateOf("4") }
    var allowSubstitutes by remember { mutableStateOf(true) }
    var enableWaitlist by remember { mutableStateOf(true) }
    var checkInMinutesStr by remember { mutableStateOf("15") }

    // Area 6 & Area 7: Scoring, Points, Placement Rewards & Per-Kill Rewards
    var killPointsPerElimStr by remember { mutableStateOf("1") }
    var booyahBonusPointsStr by remember { mutableStateOf("12") }
    var tieBreakerRule by remember { mutableStateOf("#1 Wins → Total Kills → Final Match Placement") }
    var mvpSpecialBonusAcStr by remember { mutableStateOf("50") }
    var enablePlacementRewards by remember { mutableStateOf(true) }
    val placementRewardsList = remember {
        mutableStateListOf(
            PlacementRewardDraft(1, "500"),
            PlacementRewardDraft(2, "0"),
            PlacementRewardDraft(3, "100")
        )
    }
    val totalPlacementAc by remember {
        derivedStateOf {
            if (enablePlacementRewards) {
                placementRewardsList.sumOf { it.amountAcStr.toIntOrNull() ?: 0 }
            } else 0
        }
    }
    var regOpenMillis by remember { mutableLongStateOf(now) }
    var regCloseMillis by remember { mutableLongStateOf(now + (2 * hour)) }
    var tournamentStartMillis by remember { mutableLongStateOf(now + (3 * hour)) }
    var scheduleValidationError by remember { mutableStateOf<String?>(null) }

    // Area 3: Dedicated Multiple Match Scheduling & Stages
    val draftMatches = remember {
        mutableStateListOf(
            DraftMatchState(
                matchNumber = 1,
                name = "Match 1 — Prime Arena Drop",
                mapName = "Prime Arena",
                startTimeMillis = now + (3 * hour),
                stageName = "QUALIFIERS",
                notes = "First drop. Check-in closes 15 mins before start."
            ),
            DraftMatchState(
                matchNumber = 2,
                name = "Match 2 — Citadel Rush",
                mapName = "Citadel",
                startTimeMillis = now + (4 * hour),
                stageName = "GRAND FINAL",
                notes = "Second drop. Room details released upon Match 1 completion."
            )
        )
    }

    var enablePerKill by remember { mutableStateOf(true) }
    var perKillAmountStr by remember { mutableStateOf("25") }
    var perKillScope by remember { mutableStateOf("PLAYER") } // PLAYER or TEAM
    var perKillCapStr by remember { mutableStateOf("20") }
    var rewardNotes by remember { mutableStateOf("Calculated per verified kill up to configured limit. Paid post-match verification.") }

    // Area 8: Custom Room Configuration
    var initialRoomId by remember { mutableStateOf("") }
    var initialRoomPassword by remember { mutableStateOf("") }
    var publishRoomImmediately by remember { mutableStateOf(false) }
    var roomReleaseLeadMins by remember { mutableStateOf("15") }
    var spectatorSlotsStr by remember { mutableStateOf("2") }

    // Area 9: Rules & Eligibility
    var minAccountLevelStr by remember { mutableStateOf("40") }
    var deviceRestriction by remember { mutableStateOf("Mobile Only (Emulators / PC Strictly Banned)") }
    var rules by remember {
        mutableStateOf(
            "1. Gun skins attributes: OFF.\n2. PC / Emulators strictly forbidden.\n3. Squad members must be registered.\n4. Teaming or hacking results in permanent disqualification.\n5. Official room credentials published 15 minutes before start."
        )
    }
    var refundPolicy by remember {
        mutableStateOf("100% refund processed within 24 hours if match is cancelled or postponed by organizer.")
    }

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.primaryAction,
        unfocusedBorderColor = colors.border,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        focusedLabelColor = colors.primaryAction,
        unfocusedLabelColor = colors.textSecondary,
        cursorColor = colors.primaryAction
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .imePadding()
                .clip(RoundedCornerShape(18.dp))
                .border(1.dp, colors.border, RoundedCornerShape(18.dp)),
            color = colors.background
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SportsEsports,
                                contentDescription = null,
                                tint = colors.primaryAction,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "TOURNAMENT CONFIGURATION",
                                fontWeight = FontWeight.Black,
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Text(
                            text = "Step ${currentSection + 1} of ${sectionTitles.size} • Complete 10-Area Esports Setup",
                            style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary, fontSize = 11.sp)
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("btn_close_create_tournament")) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = colors.textSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Progress Indicator
                LinearProgressIndicator(
                    progress = { (currentSection + 1).toFloat() / sectionTitles.size.toFloat() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = colors.primaryAction,
                    trackColor = colors.border.copy(alpha = 0.45f)
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Stepper / Section Tab Row
                ScrollableTabRow(
                    selectedTabIndex = currentSection,
                    containerColor = colors.surface,
                    contentColor = colors.textPrimary,
                    edgePadding = 8.dp,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            Modifier.tabIndicatorOffset(tabPositions[currentSection]),
                            color = colors.primaryAction,
                            height = 2.5.dp
                        )
                    }
                ) {
                    sectionTitles.forEachIndexed { index, title ->
                        Tab(
                            selected = currentSection == index,
                            onClick = { currentSection = index },
                            text = {
                                Text(
                                    text = title,
                                    fontSize = 11.sp,
                                    fontWeight = if (currentSection == index) FontWeight.Bold else FontWeight.Medium,
                                    color = if (currentSection == index) colors.primaryAction else colors.textSecondary
                                )
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                when (currentSection) {
                    0 -> {
                        // STEP 1: AREA 1 (BASIC INFORMATION) + AREA 4 (MODE-SPECIFIC SETTINGS)
                        SectionHeaderBadge(
                            number = "AREA 1",
                            title = "BASIC INFORMATION & THUMBNAIL BANNER"
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        // Thumbnail Picker & Preview Card
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = colors.surface),
                            border = BorderStroke(1.dp, colors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Tournament Thumbnail / Banner",
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary,
                                            fontSize = 12.sp
                                        )
                                        Text(
                                            text = "Upload from device gallery to Supabase Storage or paste URL",
                                            color = colors.textSecondary,
                                            fontSize = 10.sp
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            thumbnailPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        enabled = !isUploadingImage,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = colors.primaryAction,
                                            contentColor = colors.buttonText
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.testTag("btn_pick_tour_banner")
                                    ) {
                                        if (isUploadingImage) {
                                            CircularProgressIndicator(
                                                color = colors.buttonText,
                                                modifier = Modifier.size(14.dp),
                                                strokeWidth = 2.dp
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("UPLOADING...", color = colors.buttonText, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                        } else {
                                            Icon(Icons.Default.Image, contentDescription = null, tint = colors.buttonText, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("PICK IMAGE", color = colors.buttonText, fontWeight = FontWeight.Black, fontSize = 10.sp)
                                        }
                                    }
                                }

                                if (bannerUrl.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(120.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .border(1.dp, colors.primaryAction.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                            .testTag("img_tour_banner_preview")
                                    ) {
                                        RevoraNetworkImage(
                                            rawUrlOrPath = bannerUrl,
                                            contentDescription = "Tournament Banner Preview",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        IconButton(
                                            onClick = { bannerUrl = "" },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(26.dp)
                                                .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(13.dp))
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "Clear Banner", tint = Color.White, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = bannerUrl,
                                    onValueChange = { bannerUrl = it },
                                    label = { Text("Thumbnail / Banner Image URL") },
                                    modifier = Modifier.fillMaxWidth().testTag("input_tour_banner_url"),
                                    colors = textFieldColors,
                                    singleLine = true
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Tournament Name") },
                            modifier = Modifier.fillMaxWidth().testTag("input_tour_name"),
                            colors = textFieldColors,
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = { Text("Tournament Description") },
                            modifier = Modifier.fillMaxWidth().testTag("input_tour_desc"),
                            colors = textFieldColors
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // Tournament Type Selector
                        Text(
                            text = "Tournament Type",
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("Standard Tournament", "Esports Championship", "Daily Scrims", "Custom Room").forEach { tType ->
                                val isSelected = tournamentType == tType
                                SelectableThemeChip(
                                    label = tType,
                                    selected = isSelected,
                                    onClick = {
                                        tournamentType = tType
                                        if (tType == "Esports Championship") {
                                            if (!format.contains("Championship", ignoreCase = true)) {
                                                format = "Championship — Multi-Stage Points Table"
                                            }
                                            if (draftMatches.size == 1) {
                                                val baseTime = draftMatches.firstOrNull()?.startTimeMillis ?: tournamentStartMillis
                                                draftMatches.add(
                                                    DraftMatchState(
                                                        matchNumber = 2,
                                                        name = "Match 2 — $defaultMap",
                                                        mapName = defaultMap,
                                                        startTimeMillis = baseTime + (45 * 60_000L),
                                                        stageName = "GRAND FINAL",
                                                        notes = "Championship Match 2"
                                                    )
                                                )
                                            }
                                        } else if (format.startsWith("Championship — ", ignoreCase = true)) {
                                            format = format.removePrefix("Championship — ").trim()
                                        }
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = gameName,
                                onValueChange = { gameName = it },
                                label = { Text("Game / Category") },
                                modifier = Modifier.weight(1f),
                                colors = textFieldColors,
                                singleLine = true
                            )

                            OutlinedTextField(
                                value = mode,
                                onValueChange = { mode = it },
                                label = { Text("Match Mode") },
                                modifier = Modifier.weight(1f).testTag("input_tour_mode"),
                                colors = textFieldColors,
                                singleLine = true
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Quick Select Official Match Mode (Auto-applies Mode Preset)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        // Classic SOLO/DUO/SQUAD + All Official Revora Match Modes
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            (listOf("SOLO", "DUO", "SQUAD") + allMatchModes).distinct().forEach { m ->
                                val selected = mode.equals(m, ignoreCase = true)
                                SelectableThemeChip(
                                    label = m,
                                    selected = selected,
                                    onClick = {
                                        mode = m
                                        val preset = getPresetForMatchMode(m)
                                        defaultMap = preset.defaultMap
                                        teamSizeInt = preset.defaultTeamSize
                                        minPlayersStr = preset.defaultTeamSize.toString()
                                        maxSlotsStr = preset.defaultMaxSlots.toString()
                                        roundCountConfig = preset.defaultRoundCount
                                        headShotOnlyRule = preset.headShotOnly
                                        unlimitedAmmoRule = preset.unlimitedAmmo
                                        gunAttributesOffRule = preset.gunAttributesOff
                                        characterSkillsOnRule = preset.characterSkillsOn
                                        revivalSystemOnRule = preset.revivalEnabled
                                        weaponRestrictionRule = preset.restrictedWeapon
                                        format = if (tournamentType == "Esports Championship") {
                                            "Championship — ${preset.summaryLabel}"
                                        } else {
                                            preset.summaryLabel
                                        }
                                        if (m.equals("Free Match", ignoreCase = true)) {
                                            entryFeeStr = "0"
                                        }
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = defaultMap,
                            onValueChange = { defaultMap = it },
                            label = { Text("Primary Arena Map (Prime Arena, Citadel, Outpost, Frontier, Iron Cage)") },
                            modifier = Modifier.fillMaxWidth().testTag("input_tour_map"),
                            colors = textFieldColors,
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("Prime Arena", "Citadel", "Outpost", "Frontier", "Nexus Arena", "Iron Cage").forEach { mapOption ->
                                SelectableThemeChip(
                                    label = mapOption,
                                    selected = defaultMap.equals(mapOption, ignoreCase = true),
                                    onClick = { defaultMap = mapOption }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = format,
                            onValueChange = { format = it },
                            label = { Text("Format / Series Summary") },
                            modifier = Modifier.fillMaxWidth(),
                            colors = textFieldColors
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // AREA 4: MODE-SPECIFIC SETTINGS
                        SectionHeaderBadge(
                            number = "AREA 4",
                            title = "MODE-SPECIFIC GAMEPLAY SETTINGS ($mode)"
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = colors.surface),
                            border = BorderStroke(1.dp, colors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = roundCountConfig,
                                    onValueChange = { roundCountConfig = it },
                                    label = { Text("Rounds / Match Structure") },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = textFieldColors,
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = weaponRestrictionRule,
                                    onValueChange = { weaponRestrictionRule = it },
                                    label = { Text("Weapon & Loadout Rule") },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = textFieldColors,
                                    singleLine = true
                                )

                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SelectableThemeChip(
                                        label = if (gunAttributesOffRule) "Gun Attributes: OFF" else "Gun Attributes: ON",
                                        selected = gunAttributesOffRule,
                                        onClick = { gunAttributesOffRule = !gunAttributesOffRule }
                                    )
                                    SelectableThemeChip(
                                        label = if (unlimitedAmmoRule) "Unlimited Gloo/Ammo: YES" else "Limited Ammo: STANDARD",
                                        selected = unlimitedAmmoRule,
                                        onClick = { unlimitedAmmoRule = !unlimitedAmmoRule }
                                    )
                                    SelectableThemeChip(
                                        label = if (headShotOnlyRule) "Headshot Only: ON" else "Headshot Only: OFF",
                                        selected = headShotOnlyRule,
                                        onClick = { headShotOnlyRule = !headShotOnlyRule }
                                    )
                                    SelectableThemeChip(
                                        label = if (characterSkillsOnRule) "Character Skills: ON" else "Character Skills: OFF",
                                        selected = characterSkillsOnRule,
                                        onClick = { characterSkillsOnRule = !characterSkillsOnRule }
                                    )
                                    SelectableThemeChip(
                                        label = if (revivalSystemOnRule) "Revival System: ON" else "Revival System: OFF",
                                        selected = revivalSystemOnRule,
                                        onClick = { revivalSystemOnRule = !revivalSystemOnRule }
                                    )
                                }
                            }
                        }
                    }

                    1 -> {
                        // STEP 2: AREA 2 (ENTRY & TIMING) + AREA 5 (SLOTS & PARTICIPANTS)
                        SectionHeaderBadge(
                            number = "AREA 2 & 5",
                            title = "ENTRY FEE, SLOTS, PARTICIPANTS & TIMING (IST)"
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = entryFeeStr,
                                onValueChange = { entryFeeStr = it },
                                label = { Text("Entry Fee (AC = ₹1)") },
                                modifier = Modifier.weight(1f).testTag("input_tour_fee"),
                                colors = textFieldColors,
                                singleLine = true
                            )

                            OutlinedTextField(
                                value = maxSlotsStr,
                                onValueChange = { maxSlotsStr = it },
                                label = { Text("Max Slots / Teams") },
                                modifier = Modifier.weight(1f).testTag("input_tour_slots"),
                                colors = textFieldColors,
                                singleLine = true
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Area 5: Slots & Participants Details Card
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = colors.surface),
                            border = BorderStroke(1.dp, colors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Participant & Roster Configuration",
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    fontSize = 12.sp
                                )
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = teamSizeInt.toString(),
                                        onValueChange = { teamSizeInt = it.filter { c -> c.isDigit() }.toIntOrNull() ?: 1 },
                                        label = { Text("Players Per Slot") },
                                        modifier = Modifier.weight(1f),
                                        colors = textFieldColors,
                                        singleLine = true
                                    )
                                    OutlinedTextField(
                                        value = minPlayersStr,
                                        onValueChange = { minPlayersStr = it.filter { c -> c.isDigit() } },
                                        label = { Text("Min Players Required") },
                                        modifier = Modifier.weight(1f),
                                        colors = textFieldColors,
                                        singleLine = true
                                    )
                                    OutlinedTextField(
                                        value = checkInMinutesStr,
                                        onValueChange = { checkInMinutesStr = it.filter { c -> c.isDigit() } },
                                        label = { Text("Check-In (Mins)") },
                                        modifier = Modifier.weight(1f),
                                        colors = textFieldColors,
                                        singleLine = true
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SelectableThemeChip(
                                        label = if (allowSubstitutes) "Substitutes Allowed (Max 1)" else "No Substitutes",
                                        selected = allowSubstitutes,
                                        onClick = { allowSubstitutes = !allowSubstitutes }
                                    )
                                    SelectableThemeChip(
                                        label = if (enableWaitlist) "Waitlist Queue: ON" else "Waitlist Queue: OFF",
                                        selected = enableWaitlist,
                                        onClick = { enableWaitlist = !enableWaitlist }
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Placement Rewards Quick Access
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = colors.surface),
                            border = BorderStroke(1.dp, colors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Enable Placement Rewards", fontWeight = FontWeight.Bold, color = colors.textPrimary, fontSize = 12.sp)
                                        Text("Configure AC reward for each final placement rank", color = colors.textSecondary, fontSize = 10.sp)
                                    }
                                    Switch(
                                        checked = enablePlacementRewards,
                                        onCheckedChange = { enablePlacementRewards = it },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = colors.buttonText,
                                            checkedTrackColor = colors.primaryAction
                                        ),
                                        modifier = Modifier.testTag("switch_enable_placement_rewards")
                                    )
                                }

                                if (enablePlacementRewards) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    placementRewardsList.forEachIndexed { idx, item ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = when (item.rank) {
                                                    1 -> "1st Place (Victory!)"
                                                    2 -> "2nd Place"
                                                    3 -> "3rd Place"
                                                    else -> "${item.rank}th Place"
                                                },
                                                fontWeight = FontWeight.Bold,
                                                color = if (item.rank == 1) BooyahGold else colors.textPrimary,
                                                fontSize = 11.sp,
                                                modifier = Modifier.weight(1.2f)
                                            )

                                            OutlinedTextField(
                                                value = item.amountAcStr,
                                                onValueChange = { newVal ->
                                                    placementRewardsList[idx] = item.copy(amountAcStr = newVal.filter { it.isDigit() })
                                                },
                                                label = { Text("Reward (AC)") },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f).testTag("input_placement_ac_${item.rank}"),
                                                colors = textFieldColors
                                            )

                                            if (item.rank > 3) {
                                                IconButton(
                                                    onClick = { placementRewardsList.removeAt(idx) },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Remove rank", tint = colors.textTertiary, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(
                                            onClick = {
                                                val nextRank = (placementRewardsList.maxOfOrNull { it.rank } ?: 0) + 1
                                                placementRewardsList.add(PlacementRewardDraft(nextRank, "0"))
                                            }
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, tint = colors.primaryAction, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("ADD PLACEMENT #${placementRewardsList.size + 1}", fontSize = 11.sp, color = colors.primaryAction, fontWeight = FontWeight.Bold)
                                        }

                                        Text(
                                            text = "Total: $totalPlacementAc AC (₹$totalPlacementAc)",
                                            fontWeight = FontWeight.Black,
                                            color = colors.primaryAction,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "REGISTRATION & START TIMING (IST)",
                            fontWeight = FontWeight.Black,
                            color = colors.primaryAction,
                            fontSize = 11.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        SchedulePickerRow(
                            label = "Registration Opens",
                            valueText = DateTimeUtils.formatDateTimeIST(regOpenMillis),
                            testTag = "btn_pick_reg_open_time",
                            onClick = {
                                showDateTimePickerIST(context, regOpenMillis) { picked ->
                                    regOpenMillis = picked
                                    scheduleValidationError = null
                                }
                            }
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        SchedulePickerRow(
                            label = "Registration Cutoff / Closes",
                            valueText = DateTimeUtils.formatDateTimeIST(regCloseMillis),
                            testTag = "btn_pick_reg_close_time",
                            onClick = {
                                showDateTimePickerIST(context, regCloseMillis) { picked ->
                                    regCloseMillis = picked
                                    scheduleValidationError = null
                                }
                            }
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        SchedulePickerRow(
                            label = "Tournament Start Time",
                            valueText = DateTimeUtils.formatDateTimeIST(tournamentStartMillis),
                            testTag = "btn_pick_tour_start_time",
                            onClick = {
                                showDateTimePickerIST(context, tournamentStartMillis) { picked ->
                                    tournamentStartMillis = picked
                                    if (draftMatches.isNotEmpty()) {
                                        draftMatches[0].startTimeMillis = picked
                                    }
                                    scheduleValidationError = null
                                }
                            }
                        )

                        if (scheduleValidationError != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = scheduleValidationError!!,
                                color = CrimsonRed,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    2 -> {
                        // STEP 3: AREA 3 — DEDICATED MATCH SCHEDULE & CHAMPIONSHIP STAGES (IST)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionHeaderBadge(
                                number = "AREA 3",
                                title = "MATCH SCHEDULE & STAGES (IST)"
                            )

                            Button(
                                onClick = {
                                    val nextNumber = draftMatches.size + 1
                                    val prevTime = draftMatches.lastOrNull()?.startTimeMillis ?: tournamentStartMillis
                                    draftMatches.add(
                                        DraftMatchState(
                                            matchNumber = nextNumber,
                                            name = "Match $nextNumber — $defaultMap",
                                            mapName = defaultMap,
                                            startTimeMillis = prevTime + (45 * 60_000L),
                                            stageName = if (nextNumber == 1) "QUALIFIERS" else if (nextNumber == 2) "SEMI-FINALS" else "GRAND FINAL",
                                            notes = "Scheduled round."
                                        )
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primaryAction,
                                    contentColor = colors.buttonText
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("btn_add_scheduled_match")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, tint = colors.buttonText, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("ADD MATCH", color = colors.buttonText, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        // Quick N-Match Series Selector (lets organizers set 1..N matches cleanly)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Matches:",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textSecondary
                            )
                            listOf(1, 2, 3, 4, 6).forEach { targetCount ->
                                SelectableThemeChip(
                                    label = "$targetCount ${if (targetCount == 1) "Match" else "Matches"}",
                                    selected = draftMatches.size == targetCount,
                                    onClick = {
                                        while (draftMatches.size < targetCount) {
                                            val nextNum = draftMatches.size + 1
                                            val prevTime = draftMatches.lastOrNull()?.startTimeMillis ?: tournamentStartMillis
                                            draftMatches.add(
                                                DraftMatchState(
                                                    matchNumber = nextNum,
                                                    name = "Match $nextNum — $defaultMap",
                                                    mapName = defaultMap,
                                                    startTimeMillis = prevTime + (45 * 60_000L),
                                                    stageName = when {
                                                        nextNum == 1 && targetCount > 1 -> "QUALIFIERS"
                                                        nextNum == targetCount && targetCount > 1 -> "GRAND FINAL"
                                                        else -> "STAGE $nextNum"
                                                    },
                                                    notes = "Scheduled round."
                                                )
                                            )
                                        }
                                        while (draftMatches.size > targetCount && draftMatches.size > 1) {
                                            draftMatches.removeAt(draftMatches.lastIndex)
                                        }
                                    }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))

                        draftMatches.forEachIndexed { index, match ->
                            val formattedTimeIST = DateTimeUtils.formatDateTimeIST(match.startTimeMillis)

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                colors = CardDefaults.cardColors(containerColor = colors.surface),
                                border = BorderStroke(1.dp, colors.border),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "MATCH #${match.matchNumber} • ${match.stageName}",
                                            fontWeight = FontWeight.Black,
                                            color = colors.primaryAction,
                                            fontSize = 11.sp
                                        )

                                        if (draftMatches.size > 1) {
                                            IconButton(
                                                onClick = {
                                                    draftMatches.removeAt(index)
                                                    draftMatches.forEachIndexed { idx, m -> m.matchNumber = idx + 1 }
                                                }
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = colors.textTertiary, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }

                                    // Stage Selector per match
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf("QUALIFIERS", "QUARTER-FINALS", "SEMI-FINALS", "GRAND FINAL").forEach { stg ->
                                            SelectableThemeChip(
                                                label = stg,
                                                selected = match.stageName == stg,
                                                onClick = { match.stageName = stg }
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    OutlinedTextField(
                                        value = match.name,
                                        onValueChange = { match.name = it },
                                        label = { Text("Match Title") },
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = textFieldColors,
                                        singleLine = true
                                    )

                                    Spacer(modifier = Modifier.height(6.dp))

                                    OutlinedTextField(
                                        value = match.mapName,
                                        onValueChange = { match.mapName = it },
                                        label = { Text("Arena Map (Prime Arena, Citadel, Outpost, Frontier)") },
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = textFieldColors,
                                        singleLine = true
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))

                                    SchedulePickerRow(
                                        label = "Match #${match.matchNumber} Start Time (IST)",
                                        valueText = formattedTimeIST,
                                        testTag = "btn_pick_match_time_$index",
                                        onClick = {
                                            showDateTimePickerIST(context, match.startTimeMillis) { picked ->
                                                match.startTimeMillis = picked
                                                if (index == 0) {
                                                    tournamentStartMillis = picked
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    3 -> {
                        // STEP 4: AREA 6 (SCORING & POINTS) + AREA 7 (PRIZE & PER-KILL REWARDS)
                        SectionHeaderBadge(
                            number = "AREA 6 & 7",
                            title = "SCORING SYSTEM, POINTS TABLE & PER-KILL REWARDS"
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        // Area 6: Scoring & Points Table Card
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = colors.surface),
                            border = BorderStroke(1.dp, colors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Official Standings Points & Tie-Breaker System",
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    fontSize = 12.sp
                                )
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = killPointsPerElimStr,
                                        onValueChange = { killPointsPerElimStr = it.filter { ch -> ch.isDigit() } },
                                        label = { Text("Points Per Kill") },
                                        modifier = Modifier.weight(1f),
                                        colors = textFieldColors,
                                        singleLine = true
                                    )
                                    OutlinedTextField(
                                        value = booyahBonusPointsStr,
                                        onValueChange = { booyahBonusPointsStr = it.filter { ch -> ch.isDigit() } },
                                        label = { Text("1st Place (#1 Win) Pts") },
                                        modifier = Modifier.weight(1f),
                                        colors = textFieldColors,
                                        singleLine = true
                                    )
                                    OutlinedTextField(
                                        value = mvpSpecialBonusAcStr,
                                        onValueChange = { mvpSpecialBonusAcStr = it.filter { ch -> ch.isDigit() } },
                                        label = { Text("MVP Bonus (AC)") },
                                        modifier = Modifier.weight(1f),
                                        colors = textFieldColors,
                                        singleLine = true
                                    )
                                }
                                OutlinedTextField(
                                    value = tieBreakerRule,
                                    onValueChange = { tieBreakerRule = it },
                                    label = { Text("Tie-Breaker Priority Rule") },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = textFieldColors,
                                    singleLine = true
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Area 7: Per-Kill Reward Configuration Card
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = colors.surface),
                            border = BorderStroke(1.dp, colors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Enable Per-Kill Reward", fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                        Text("Offer an instant AC bounty for every confirmed kill", style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary, fontSize = 11.sp))
                                    }

                                    Switch(
                                        checked = enablePerKill,
                                        onCheckedChange = { enablePerKill = it },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = colors.buttonText,
                                            checkedTrackColor = colors.primaryAction
                                        ),
                                        modifier = Modifier.testTag("switch_enable_per_kill")
                                    )
                                }

                                if (enablePerKill) {
                                    Spacer(modifier = Modifier.height(12.dp))

                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = perKillAmountStr,
                                            onValueChange = { perKillAmountStr = it.filter { ch -> ch.isDigit() } },
                                            label = { Text("Reward Per Kill (AC)") },
                                            modifier = Modifier.weight(1f).testTag("input_reward_per_kill"),
                                            colors = textFieldColors
                                        )

                                        OutlinedTextField(
                                            value = perKillCapStr,
                                            onValueChange = { perKillCapStr = it.filter { ch -> ch.isDigit() } },
                                            label = { Text("Reward Cap (Max Kills)") },
                                            modifier = Modifier.weight(1f),
                                            colors = textFieldColors
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Participants receive their earned per-kill AC rewards independently of their placement rank, even if eliminated first or with 0 placement reward.",
                                        fontSize = 10.sp,
                                        color = colors.textSecondary
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        SelectableThemeChip(
                                            label = "Individual Player Scope",
                                            selected = perKillScope == "PLAYER",
                                            onClick = { perKillScope = "PLAYER" },
                                            modifier = Modifier.weight(1f)
                                        )
                                        SelectableThemeChip(
                                            label = "Team Total Scope",
                                            selected = perKillScope == "TEAM",
                                            onClick = { perKillScope = "TEAM" },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    OutlinedTextField(
                                        value = rewardNotes,
                                        onValueChange = { rewardNotes = it },
                                        label = { Text("Reward Calculation Notes") },
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = textFieldColors
                                    )
                                }
                            }
                        }
                    }

                    4 -> {
                        // STEP 5: AREA 8 — CUSTOM ROOM CONFIGURATION
                        SectionHeaderBadge(
                            number = "AREA 8",
                            title = "CUSTOM ROOM CREDENTIALS & RELEASE CONFIG"
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Configure custom room credentials now or keep them hidden until the scheduled release window before match start.",
                            style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary, fontSize = 11.sp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = initialRoomId,
                            onValueChange = { initialRoomId = it },
                            label = { Text("Custom Room ID (Optional initial)") },
                            modifier = Modifier.fillMaxWidth().testTag("input_init_room_id"),
                            colors = textFieldColors,
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = initialRoomPassword,
                            onValueChange = { initialRoomPassword = it },
                            label = { Text("Custom Room Password (Optional initial)") },
                            modifier = Modifier.fillMaxWidth().testTag("input_init_room_pass"),
                            colors = textFieldColors,
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = roomReleaseLeadMins,
                                onValueChange = { roomReleaseLeadMins = it.filter { c -> c.isDigit() } },
                                label = { Text("Release Lead Time (Mins)") },
                                modifier = Modifier.weight(1f),
                                colors = textFieldColors,
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = spectatorSlotsStr,
                                onValueChange = { spectatorSlotsStr = it.filter { c -> c.isDigit() } },
                                label = { Text("Official Spectator Slots") },
                                modifier = Modifier.weight(1f),
                                colors = textFieldColors,
                                singleLine = true
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = colors.surface),
                            border = BorderStroke(1.dp, colors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Publish Room Credentials Immediately", fontWeight = FontWeight.Bold, color = colors.textPrimary, fontSize = 12.sp)
                                    Text("Only confirmed registered participants can view published credentials", color = colors.textSecondary, fontSize = 10.sp)
                                }
                                Switch(
                                    checked = publishRoomImmediately,
                                    onCheckedChange = { publishRoomImmediately = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = colors.buttonText,
                                        checkedTrackColor = colors.primaryAction
                                    )
                                )
                            }
                        }
                    }

                    5 -> {
                        // STEP 6: AREA 9 — RULES, ELIGIBILITY & FAIR PLAY POLICY
                        SectionHeaderBadge(
                            number = "AREA 9",
                            title = "ELIGIBILITY, ANTI-CHEAT RULES & REFUND POLICY"
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = minAccountLevelStr,
                                onValueChange = { minAccountLevelStr = it.filter { c -> c.isDigit() } },
                                label = { Text("Min Account Level") },
                                modifier = Modifier.weight(1f),
                                colors = textFieldColors,
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = deviceRestriction,
                                onValueChange = { deviceRestriction = it },
                                label = { Text("Device Policy") },
                                modifier = Modifier.weight(1.6f),
                                colors = textFieldColors,
                                singleLine = true
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = rules,
                            onValueChange = { rules = it },
                            label = { Text("Official Tournament & Fair-Play Rules") },
                            modifier = Modifier.fillMaxWidth().height(120.dp),
                            colors = textFieldColors
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = refundPolicy,
                            onValueChange = { refundPolicy = it },
                            label = { Text("Cancellation & Refund Policy") },
                            modifier = Modifier.fillMaxWidth().height(80.dp),
                            colors = textFieldColors
                        )
                    }

                    6 -> {
                        // STEP 7: AREA 10 — REVIEW & PUBLISH TOURNAMENT
                        SectionHeaderBadge(
                            number = "AREA 10",
                            title = "COMPLETE CONFIGURATION REVIEW & PUBLISH"
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = colors.surface),
                            border = BorderStroke(1.dp, colors.border),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                if (bannerUrl.isNotBlank()) {
                                    RevoraNetworkImage(
                                        rawUrlOrPath = bannerUrl,
                                        contentDescription = name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(110.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = StatusSuccess,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = tournamentType.uppercase(),
                                        color = colors.primaryAction,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    )
                                }
                                Text(
                                    text = name,
                                    fontWeight = FontWeight.Black,
                                    color = colors.textPrimary,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "$mode • $defaultMap • ${draftMatches.size} Scheduled Match(es) • Max $maxSlotsStr Slots",
                                    color = colors.primaryAction,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                HorizontalDivider(color = colors.divider)
                                Spacer(modifier = Modifier.height(8.dp))

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(text = "Entry Fee: ${entryFeeStr.ifBlank { "0" }} AC (₹${entryFeeStr.ifBlank { "0" }})", color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                    Text(
                                        text = if (enablePlacementRewards) "Placement Pool: $totalPlacementAc AC (₹$totalPlacementAc)" else "Placement Rewards: Disabled",
                                        color = StatusSuccess,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }

                                if (enablePlacementRewards) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Placements: " + placementRewardsList.sortedBy { it.rank }.joinToString(" • ") { "#${it.rank}: ${it.amountAcStr} AC" },
                                        color = colors.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Mode Rules: $roundCountConfig • $weaponRestrictionRule • " +
                                        (if (gunAttributesOffRule) "Gun Attr OFF" else "Gun Attr ON") + " • " +
                                        (if (headShotOnlyRule) "Headshot Only" else "Standard Damage"),
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )

                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Reg Opens: ${DateTimeUtils.formatDateTimeIST(regOpenMillis)}",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = "Reg Closes: ${DateTimeUtils.formatDateTimeIST(regCloseMillis)}",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = "Tournament Start: ${DateTimeUtils.formatDateTimeIST(tournamentStartMillis)}",
                                    color = colors.primaryAction,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )

                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (enablePerKill) "Per-Kill: $perKillAmountStr AC per kill (Cap: $perKillCapStr kills • Scope: $perKillScope)" else "Per-Kill: Disabled",
                                    color = if (enablePerKill) colors.textPrimary else colors.textTertiary,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = "Eligibility: Min Level $minAccountLevelStr • $deviceRestriction",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )

                                Spacer(modifier = Modifier.height(8.dp))
                                Text(text = "Scheduled Matches:", fontWeight = FontWeight.Bold, color = colors.textPrimary, fontSize = 11.sp)
                                draftMatches.forEach { m ->
                                    val timeIST = DateTimeUtils.formatDateTimeIST(m.startTimeMillis)
                                    Text(
                                        text = "• [${m.stageName}] ${m.name} (${m.mapName}) — $timeIST",
                                        color = colors.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Bottom Action buttons (Back, Next, Publish)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (currentSection > 0) {
                        OutlinedButton(
                            onClick = { currentSection-- },
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, colors.border),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary)
                        ) {
                            Text("BACK", fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        }
                    }

                    if (currentSection < sectionTitles.size - 1) {
                        Button(
                            onClick = { currentSection++ },
                            modifier = Modifier.weight(1f).testTag("btn_create_tour_next"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primaryAction,
                                contentColor = colors.buttonText
                            )
                        ) {
                            Text("NEXT", fontWeight = FontWeight.Bold, color = colors.buttonText)
                        }
                    } else {
                        Button(
                            onClick = {
                                if (effectiveSubmitting || isUploadingImage) return@Button
                                val matchTime = draftMatches.firstOrNull()?.startTimeMillis ?: tournamentStartMillis
                                if (regOpenMillis > regCloseMillis) {
                                    scheduleValidationError = "Registration Open time must be before Registration Close time."
                                    currentSection = 1
                                    return@Button
                                }
                                if (regCloseMillis > matchTime) {
                                    scheduleValidationError = "Registration Close time must be on or before Tournament Start time."
                                    currentSection = 1
                                    return@Button
                                }
                                if (com.example.data.remote.SupabaseConfig.isLocalDeviceUri(bannerUrl)) {
                                    scheduleValidationError = "Please wait for the banner upload to finish or clear the local image URI."
                                    currentSection = 0
                                    return@Button
                                }

                                localSubmitting = true
                                val tourId = draftTournamentId
                                val fee = entryFeeStr.toDoubleOrNull() ?: 0.0
                                val slots = maxSlotsStr.toIntOrNull() ?: 12
                                val perKillAcInt = if (enablePerKill) maxOf(0, perKillAmountStr.toIntOrNull() ?: 20) else 0
                                val perKillCapInt = maxOf(1, perKillCapStr.toIntOrNull() ?: 20)

                                val placementsMap = if (enablePlacementRewards) {
                                    placementRewardsList.associate { it.rank to maxOf(0, it.amountAcStr.toIntOrNull() ?: 0) }
                                } else {
                                    emptyMap()
                                }

                                val enrichedNotes = buildString {
                                    append(rewardNotes.trim())
                                    append(" | Type: $tournamentType")
                                    append(" | ModeRules: $roundCountConfig, $weaponRestrictionRule")
                                    append(" | Scoring: ${killPointsPerElimStr}pt/kill, #1Win ${booyahBonusPointsStr}pt, TieBreaker: $tieBreakerRule")
                                    append(" | MinLvl: $minAccountLevelStr, Device: $deviceRestriction")
                                }

                                val rewardConfig = TournamentRewardConfig(
                                    enablePlacementRewards = enablePlacementRewards,
                                    placementRewards = placementsMap,
                                    enablePerKillReward = enablePerKill,
                                    perKillAc = perKillAcInt,
                                    maxEligibleKillsCap = perKillCapInt,
                                    notes = enrichedNotes
                                )
                                val rewardNotesJson = rewardConfig.toJsonString()
                                val totalPrizePoolInr = rewardConfig.totalPlacementLiabilityAc.toDouble()
                                val firstPrizeInr = (placementsMap[1] ?: 0).toDouble()
                                val secondPrizeInr = (placementsMap[2] ?: 0).toDouble()
                                val canonicalDbGameMode = com.example.util.TournamentUtils.normalizeDatabaseGameMode(
                                    rawMode = mode,
                                    teamSize = teamSizeInt
                                )
                                val canonicalFormat = com.example.util.TournamentUtils.normalizeDatabaseMatchType(
                                    rawMode = mode,
                                    rawFormat = format
                                )

                                val createdTournament = TournamentEntity(
                                    id = tourId,
                                    name = name.trim().ifBlank { "Revora Custom Tournament" },
                                    game = gameName.trim().ifBlank { "Revora Esports" },
                                    mode = canonicalDbGameMode,
                                    mapName = defaultMap.trim().ifBlank { "Prime Arena" },
                                    entryFee = fee,
                                    prizePool = totalPrizePoolInr,
                                    firstPrize = firstPrizeInr,
                                    secondPrize = secondPrizeInr,
                                    perKillPrize = perKillAcInt.toDouble(),
                                    maxSlots = slots,
                                    registeredSlots = 0,
                                    status = "REGISTRATION_OPEN",
                                    matchTimeMillis = matchTime,
                                    registrationDeadlineMillis = regCloseMillis,
                                    registrationOpenMillis = regOpenMillis,
                                    rules = rules,
                                    format = canonicalFormat,
                                    roomId = initialRoomId.ifBlank { null },
                                    roomPassword = initialRoomPassword.ifBlank { null },
                                    roomReleased = publishRoomImmediately && initialRoomId.isNotBlank(),
                                    organizerName = "Revora Organizer",
                                    organizerId = "org_verified",
                                    description = description,
                                    refundPolicy = refundPolicy,
                                    bannerUrl = bannerUrl.trim(),
                                    enablePerKillReward = enablePerKill,
                                    rewardPerKill = perKillAcInt.toDouble(),
                                    rewardScope = perKillScope,
                                    rewardCapKills = perKillCapInt,
                                    rewardNotes = rewardNotesJson
                                )

                                val createdMatches = draftMatches.distinctBy { it.matchNumber }.map { dm ->
                                    val mStartTime = dm.startTimeMillis
                                    val stableMatchId = dm.id.takeIf { com.example.util.TournamentUtils.isValidUuid(it) }
                                        ?: UUID.nameUUIDFromBytes("$tourId-match-${dm.matchNumber}".toByteArray()).toString()
                                    val leadMins = (roomReleaseLeadMins.toIntOrNull() ?: 15).coerceIn(5, 120)
                                    val checkInMins = (checkInMinutesStr.toIntOrNull() ?: 15).coerceIn(5, 120)
                                    TournamentMatchEntity(
                                        id = stableMatchId,
                                        tournamentId = tourId,
                                        matchNumber = dm.matchNumber,
                                        roundNumber = dm.roundNumber,
                                        name = dm.name,
                                        mapName = dm.mapName,
                                        matchDateMillis = mStartTime,
                                        startTimeMillis = mStartTime,
                                        expectedEndTimeMillis = mStartTime + (dm.durationMinutes * 60_000L),
                                        checkInDeadlineMillis = mStartTime - (checkInMins * 60_000L),
                                        status = "SCHEDULED",
                                        notes = "[${dm.stageName}] ${dm.notes}".trim(),
                                        roomId = if (publishRoomImmediately) initialRoomId else null,
                                        roomPassword = if (publishRoomImmediately) initialRoomPassword else null,
                                        roomCreationStatus = if (initialRoomId.isNotBlank()) "CREATED" else "PENDING",
                                        roomOpeningTimeMillis = mStartTime - (leadMins * 60_000L),
                                        isRoomPublished = publishRoomImmediately,
                                        overridePerKill = dm.overridePerKill,
                                        matchRewardPerKill = dm.matchPerKillReward
                                    )
                                }

                                onCreate(createdTournament, createdMatches)
                            },
                            enabled = !isUploadingImage && !effectiveSubmitting,
                            modifier = Modifier.weight(1f).testTag("btn_submit_create_tournament"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primaryAction,
                                contentColor = colors.buttonText
                            )
                        ) {
                            Text(
                                text = if (effectiveSubmitting) "PUBLISHING..." else "PUBLISH TOURNAMENT",
                                fontWeight = FontWeight.Black,
                                color = colors.buttonText
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeaderBadge(
    number: String,
    title: String
) {
    val colors = LocalAppColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            color = colors.primaryAction.copy(alpha = 0.14f),
            shape = RoundedCornerShape(6.dp)
        ) {
            Text(
                text = number,
                color = colors.primaryAction,
                fontWeight = FontWeight.Black,
                fontSize = 10.sp,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
            )
        }
        Text(
            text = title,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SelectableThemeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) colors.primaryAction else colors.surface)
            .border(
                1.dp,
                if (selected) colors.primaryAction else colors.border,
                RoundedCornerShape(8.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 11.sp,
            color = if (selected) colors.buttonText else colors.textPrimary
        )
    }
}

@Composable
fun SchedulePickerRow(
    label: String,
    valueText: String,
    testTag: String,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag(testTag),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        border = BorderStroke(1.dp, colors.border),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = colors.textSecondary,
                        fontSize = 10.sp
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                )
            }
            OutlinedButton(
                onClick = onClick,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primaryAction),
                border = BorderStroke(1.dp, colors.primaryAction.copy(alpha = 0.7f)),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("PICK IST", fontWeight = FontWeight.Bold, fontSize = 10.sp)
            }
        }
    }
}
