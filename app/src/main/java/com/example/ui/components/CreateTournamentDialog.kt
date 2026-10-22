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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.util.MatchRewardCalculator
import com.example.util.TournamentRewardConfig
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.local.TournamentEntity
import com.example.data.local.TournamentMatchEntity
import com.example.ui.theme.BooyahGold
import com.example.ui.theme.CardDark
import com.example.ui.theme.CardElevated
import com.example.ui.theme.CrimsonRed
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FireOrange
import com.example.ui.theme.FlameYellow
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.OutlineBorder
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VoidBlack
import com.example.util.DateTimeUtils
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

@Composable
fun CreateTournamentDialog(
    onDismiss: () -> Unit,
    isUploadingImage: Boolean = false,
    onUploadBannerImage: (Context, Uri, (String) -> Unit) -> Unit = { _, uri, cb -> cb(uri.toString()) },
    onCreate: (TournamentEntity, List<TournamentMatchEntity>) -> Unit
) {
    val context = LocalContext.current
    val now = remember { System.currentTimeMillis() }
    val hour = 3600_000L

    var currentSection by remember { mutableIntStateOf(0) }
    val sectionTitles = listOf(
        "1. Basic Info",
        "2. Entry & Timing",
        "3. Match Schedule",
        "4. Per-Kill Rewards",
        "5. Custom Room",
        "6. Rules & Policy",
        "7. Review & Publish"
    )

    // Section 1: Basic Information + Thumbnail Banner
    var name by remember { mutableStateOf("Free Fire National Scrims") }
    var description by remember { mutableStateOf("Competitive custom battle royale tournament with verified points tally.") }
    var gameName by remember { mutableStateOf("Free Fire") }
    var mode by remember { mutableStateOf("SQUAD") } // SOLO, DUO, SQUAD
    var defaultMap by remember { mutableStateOf("Bermuda") }
    var format by remember { mutableStateOf("Battle Royale — Official Points Table") }
    var bannerUrl by remember { mutableStateOf("") }

    val thumbnailPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            onUploadBannerImage(context, uri) { uploadedUrl ->
                bannerUrl = uploadedUrl
            }
        }
    }

    // Section 2: Registration, Entry Fee, Placement Rewards & Schedule
    var entryFeeStr by remember { mutableStateOf("50") }
    var maxSlotsStr by remember { mutableStateOf("12") }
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

    // Section 3: Dedicated Multiple Match Scheduling (Manual per-match startTimeMillis)
    val draftMatches = remember {
        mutableStateListOf(
            DraftMatchState(
                matchNumber = 1,
                name = "Match 1 — Bermuda Drop",
                mapName = "Bermuda",
                startTimeMillis = now + (3 * hour),
                notes = "First drop. Check-in closes 15 mins before start."
            ),
            DraftMatchState(
                matchNumber = 2,
                name = "Match 2 — Purgatory Rush",
                mapName = "Purgatory",
                startTimeMillis = now + (4 * hour),
                notes = "Second drop. Room details released upon Match 1 completion."
            )
        )
    }

    // Section 4: Per-Kill Reward Configuration
    var enablePerKill by remember { mutableStateOf(true) }
    var perKillAmountStr by remember { mutableStateOf("25") }
    var perKillScope by remember { mutableStateOf("PLAYER") } // PLAYER or TEAM
    var perKillCapStr by remember { mutableStateOf("20") }
    var rewardNotes by remember { mutableStateOf("Calculated per verified kill up to configured limit. Paid post-match verification.") }

    // Section 5: Custom Room Management
    var initialRoomId by remember { mutableStateOf("") }
    var initialRoomPassword by remember { mutableStateOf("") }
    var publishRoomImmediately by remember { mutableStateOf(false) }

    // Section 6: Rules & Policy
    var rules by remember {
        mutableStateOf(
            "1. Gun skins attributes: OFF.\n2. PC / Emulators strictly forbidden.\n3. Squad members must be registered.\n4. Teaming or hacking results in permanent disqualification.\n5. Official room credentials published 15 minutes before start."
        )
    }
    var refundPolicy by remember {
        mutableStateOf("100% refund processed within 24 hours if match is cancelled or postponed by organizer.")
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, OutlineBorder, RoundedCornerShape(16.dp)),
            color = SurfaceDark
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
                        Text(
                            text = "TOURNAMENT CONFIGURATION",
                            fontWeight = FontWeight.Black,
                            color = TextPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Free Fire Community Tournament & Custom Rooms",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary, fontSize = 11.sp)
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("btn_close_create_tournament")) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Stepper / Section Tab Row
                ScrollableTabRow(
                    selectedTabIndex = currentSection,
                    containerColor = CardDark,
                    edgePadding = 8.dp,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            Modifier.tabIndicatorOffset(tabPositions[currentSection]),
                            color = FireOrange,
                            height = 2.dp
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
                                    fontWeight = if (currentSection == index) FontWeight.Bold else FontWeight.Normal,
                                    color = if (currentSection == index) FireOrange else TextSecondary
                                )
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                when (currentSection) {
                    0 -> {
                        // SECTION 1: BASIC INFORMATION & THUMBNAIL BANNER
                        Text("1. BASIC INFORMATION & THUMBNAIL", fontWeight = FontWeight.Bold, color = FlameYellow, fontSize = 12.sp)
                        Spacer(modifier = Modifier.height(10.dp))

                        // Thumbnail Picker & Preview Card
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = CardElevated),
                            border = BorderStroke(1.dp, OutlineBorder),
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
                                            color = TextPrimary,
                                            fontSize = 12.sp
                                        )
                                        Text(
                                            text = "Upload from device gallery to Supabase Storage or paste URL",
                                            color = TextSecondary,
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
                                        colors = ButtonDefaults.buttonColors(containerColor = FireOrange),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.testTag("btn_pick_tour_banner")
                                    ) {
                                        if (isUploadingImage) {
                                            CircularProgressIndicator(
                                                color = VoidBlack,
                                                modifier = Modifier.size(14.dp),
                                                strokeWidth = 2.dp
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("UPLOADING...", color = VoidBlack, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                        } else {
                                            Icon(Icons.Default.Image, contentDescription = null, tint = VoidBlack, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("PICK IMAGE", color = VoidBlack, fontWeight = FontWeight.Black, fontSize = 10.sp)
                                        }
                                    }
                                }

                                if (bannerUrl.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(110.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .border(1.dp, FireOrange.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                            .testTag("img_tour_banner_preview")
                                    ) {
                                        AsyncImage(
                                            model = bannerUrl,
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
                                                .background(VoidBlack.copy(alpha = 0.75f), RoundedCornerShape(13.dp))
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "Clear Banner", tint = CrimsonRed, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = bannerUrl,
                                    onValueChange = { bannerUrl = it },
                                    label = { Text("Thumbnail / Banner Image URL") },
                                    modifier = Modifier.fillMaxWidth().testTag("input_tour_banner_url"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = FireOrange,
                                        unfocusedBorderColor = OutlineBorder,
                                        focusedTextColor = TextPrimary,
                                        unfocusedTextColor = TextPrimary
                                    ),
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
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = FireOrange, unfocusedBorderColor = OutlineBorder, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = { Text("Tournament Description") },
                            modifier = Modifier.fillMaxWidth().testTag("input_tour_desc"),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = FireOrange, unfocusedBorderColor = OutlineBorder, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = gameName,
                                onValueChange = { gameName = it },
                                label = { Text("Game") },
                                modifier = Modifier.weight(1f),
                                readOnly = true,
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = FireOrange, unfocusedBorderColor = OutlineBorder, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                            )

                            OutlinedTextField(
                                value = mode,
                                onValueChange = { mode = it },
                                label = { Text("Mode (SOLO/DUO/SQUAD)") },
                                modifier = Modifier.weight(1f).testTag("input_tour_mode"),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = FireOrange, unfocusedBorderColor = OutlineBorder, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("SOLO", "DUO", "SQUAD").forEach { m ->
                                val selected = mode.equals(m, ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (selected) FireOrange else CardElevated)
                                        .border(1.dp, if (selected) FireOrange else OutlineBorder, RoundedCornerShape(6.dp))
                                        .clickable { mode = m }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = m,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = if (selected) VoidBlack else TextSecondary
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = defaultMap,
                            onValueChange = { defaultMap = it },
                            label = { Text("Primary Map (e.g. Bermuda, Purgatory, Kalahari)") },
                            modifier = Modifier.fillMaxWidth().testTag("input_tour_map"),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = FireOrange, unfocusedBorderColor = OutlineBorder, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = format,
                            onValueChange = { format = it },
                            label = { Text("Format Description") },
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = FireOrange, unfocusedBorderColor = OutlineBorder, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                        )
                    }

                    1 -> {
                        // SECTION 2: REGISTRATION, ENTRY FEE & MANUAL TOURNAMENT TIMING
                        Text("2. REGISTRATION, ENTRY FEE & SCHEDULE (IST)", fontWeight = FontWeight.Bold, color = FlameYellow, fontSize = 12.sp)
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = entryFeeStr,
                                onValueChange = { entryFeeStr = it },
                                label = { Text("Entry Fee (₹ INR)") },
                                modifier = Modifier.weight(1f).testTag("input_tour_fee"),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = FireOrange, unfocusedBorderColor = OutlineBorder, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                            )

                            OutlinedTextField(
                                value = maxSlotsStr,
                                onValueChange = { maxSlotsStr = it },
                                label = { Text("Max Slots / Teams") },
                                modifier = Modifier.weight(1f).testTag("input_tour_slots"),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = FireOrange, unfocusedBorderColor = OutlineBorder, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                            )
                        }

                        // Placement Rewards Configuration Card
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = CardElevated),
                            border = BorderStroke(1.dp, OutlineBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Enable Placement Rewards", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 12.sp)
                                        Text("Configure AC reward for each final placement rank", color = TextSecondary, fontSize = 10.sp)
                                    }
                                    Switch(
                                        checked = enablePlacementRewards,
                                        onCheckedChange = { enablePlacementRewards = it },
                                        colors = SwitchDefaults.colors(checkedThumbColor = VoidBlack, checkedTrackColor = FireOrange),
                                        modifier = Modifier.testTag("switch_enable_placement_rewards")
                                    )
                                }

                                if (enablePlacementRewards) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Note: A placement reward of 0 AC means the participant receives no placement prize, but they still earn their per-kill rewards.",
                                        fontSize = 10.sp,
                                        color = TextTertiary
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))

                                    placementRewardsList.forEachIndexed { idx, item ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = when (item.rank) {
                                                    1 -> "1st Place (Booyah!)"
                                                    2 -> "2nd Place"
                                                    3 -> "3rd Place"
                                                    else -> "${item.rank}th Place"
                                                },
                                                fontWeight = FontWeight.Bold,
                                                color = if (item.rank == 1) BooyahGold else TextPrimary,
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
                                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = FireOrange, unfocusedBorderColor = OutlineBorder, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                                            )

                                            if (item.rank > 3) {
                                                IconButton(
                                                    onClick = {
                                                        placementRewardsList.removeAt(idx)
                                                    },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Remove rank", tint = TextTertiary, modifier = Modifier.size(16.dp))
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
                                            Icon(Icons.Default.Add, contentDescription = null, tint = FireOrange, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("ADD PLACEMENT #${placementRewardsList.size + 1}", fontSize = 11.sp, color = FireOrange, fontWeight = FontWeight.Bold)
                                        }

                                        Text(
                                            text = "Total: $totalPlacementAc AC (₹${totalPlacementAc / 10})",
                                            fontWeight = FontWeight.Black,
                                            color = BooyahGold,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "MANUAL REGISTRATION & START TIMING (IST)",
                            fontWeight = FontWeight.Black,
                            color = ElectricCyan,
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
                        // SECTION 3: DEDICATED MATCH SCHEDULING (Manual Date/Time per Match in IST)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("3. INDIVIDUAL MATCH SCHEDULE (IST)", fontWeight = FontWeight.Bold, color = FlameYellow, fontSize = 12.sp)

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
                                            notes = "Scheduled round."
                                        )
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CardElevated),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("btn_add_scheduled_match")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, tint = FireOrange, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("ADD MATCH", color = FireOrange, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        draftMatches.forEachIndexed { index, match ->
                            val formattedTimeIST = DateTimeUtils.formatDateTimeIST(match.startTimeMillis)

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                colors = CardDefaults.cardColors(containerColor = CardElevated),
                                border = BorderStroke(1.dp, OutlineBorder)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "MATCH #${match.matchNumber}",
                                            fontWeight = FontWeight.Black,
                                            color = FireOrange,
                                            fontSize = 11.sp
                                        )

                                        if (draftMatches.size > 1) {
                                            IconButton(
                                                onClick = {
                                                    draftMatches.removeAt(index)
                                                    draftMatches.forEachIndexed { idx, m -> m.matchNumber = idx + 1 }
                                                }
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = TextTertiary, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }

                                    OutlinedTextField(
                                        value = match.name,
                                        onValueChange = { match.name = it },
                                        label = { Text("Match Title") },
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = FireOrange, unfocusedBorderColor = OutlineBorder, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary),
                                        singleLine = true
                                    )

                                    Spacer(modifier = Modifier.height(6.dp))

                                    OutlinedTextField(
                                        value = match.mapName,
                                        onValueChange = { match.mapName = it },
                                        label = { Text("Map (Bermuda, Purgatory, Kalahari, Alpine)") },
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = FireOrange, unfocusedBorderColor = OutlineBorder, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary),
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
                        // SECTION 4: PER-KILL REWARD CONFIGURATION
                        Text("4. PER-KILL REWARDS CONFIGURATION", fontWeight = FontWeight.Bold, color = FlameYellow, fontSize = 12.sp)
                        Spacer(modifier = Modifier.height(10.dp))

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = CardElevated),
                            border = BorderStroke(1.dp, OutlineBorder)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Enable Per-Kill Reward", fontWeight = FontWeight.Bold, color = TextPrimary)
                                        Text("Offer a cash bounty for every confirmed kill", style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary, fontSize = 11.sp))
                                    }

                                    Switch(
                                        checked = enablePerKill,
                                        onCheckedChange = { enablePerKill = it },
                                        colors = SwitchDefaults.colors(checkedThumbColor = VoidBlack, checkedTrackColor = FireOrange),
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
                                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = FireOrange, unfocusedBorderColor = OutlineBorder, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                                        )

                                        OutlinedTextField(
                                            value = perKillCapStr,
                                            onValueChange = { perKillCapStr = it.filter { ch -> ch.isDigit() } },
                                            label = { Text("Reward Cap (Max Kills)") },
                                            modifier = Modifier.weight(1f),
                                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = FireOrange, unfocusedBorderColor = OutlineBorder, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Participants receive their earned per-kill AC rewards independently of their placement rank, even if eliminated first or with 0 placement reward.",
                                        fontSize = 10.sp,
                                        color = TextSecondary
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (perKillScope == "PLAYER") FireOrange else CardDark)
                                                .clickable { perKillScope = "PLAYER" }
                                                .padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("Individual Player Scope", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (perKillScope == "PLAYER") VoidBlack else TextSecondary)
                                        }

                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (perKillScope == "TEAM") FireOrange else CardDark)
                                                .clickable { perKillScope = "TEAM" }
                                                .padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("Team Total Scope", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (perKillScope == "TEAM") VoidBlack else TextSecondary)
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    OutlinedTextField(
                                        value = rewardNotes,
                                        onValueChange = { rewardNotes = it },
                                        label = { Text("Reward Calculation Notes") },
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = FireOrange, unfocusedBorderColor = OutlineBorder, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                                    )
                                }
                            }
                        }
                    }

                    4 -> {
                        // SECTION 5: CUSTOM ROOM MANAGEMENT
                        Text("5. CUSTOM ROOM MANAGEMENT", fontWeight = FontWeight.Bold, color = FlameYellow, fontSize = 12.sp)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "You can enter your custom room credentials now or save as draft and publish 15 minutes before the match start.",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary, fontSize = 11.sp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = initialRoomId,
                            onValueChange = { initialRoomId = it },
                            label = { Text("Custom Room ID (Optional initial)") },
                            modifier = Modifier.fillMaxWidth().testTag("input_init_room_id"),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = FireOrange, unfocusedBorderColor = OutlineBorder, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = initialRoomPassword,
                            onValueChange = { initialRoomPassword = it },
                            label = { Text("Custom Room Password (Optional initial)") },
                            modifier = Modifier.fillMaxWidth().testTag("input_init_room_pass"),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = FireOrange, unfocusedBorderColor = OutlineBorder, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Publish Room Credentials Immediately", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 12.sp)
                                Text("If disabled, credentials remain confidential draft", color = TextSecondary, fontSize = 10.sp)
                            }
                            Switch(
                                checked = publishRoomImmediately,
                                onCheckedChange = { publishRoomImmediately = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = VoidBlack, checkedTrackColor = FireOrange)
                            )
                        }
                    }

                    5 -> {
                        // SECTION 6: RULES & CANCELLATION POLICY
                        Text("6. RULES & CANCELLATION POLICY", fontWeight = FontWeight.Bold, color = FlameYellow, fontSize = 12.sp)
                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = rules,
                            onValueChange = { rules = it },
                            label = { Text("Official Tournament Rules") },
                            modifier = Modifier.fillMaxWidth().height(120.dp),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = FireOrange, unfocusedBorderColor = OutlineBorder, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = refundPolicy,
                            onValueChange = { refundPolicy = it },
                            label = { Text("Cancellation & Refund Policy") },
                            modifier = Modifier.fillMaxWidth().height(80.dp),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = FireOrange, unfocusedBorderColor = OutlineBorder, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                        )
                    }

                    6 -> {
                        // SECTION 7: REVIEW & PUBLISH
                        Text("7. REVIEW & PUBLISH TOURNAMENT", fontWeight = FontWeight.Bold, color = StatusSuccess, fontSize = 12.sp)
                        Spacer(modifier = Modifier.height(10.dp))

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = CardElevated),
                            border = BorderStroke(1.dp, OutlineBorder)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                if (bannerUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = bannerUrl,
                                        contentDescription = name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(100.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                }
                                Text(text = name, fontWeight = FontWeight.Black, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                                Text(text = "$mode • $defaultMap • ${draftMatches.size} Scheduled Match(es)", color = FireOrange, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Spacer(modifier = Modifier.height(6.dp))

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(text = "Entry Fee: ₹${entryFeeStr.ifBlank { "0" }}", color = TextSecondary, fontSize = 12.sp)
                                    Text(text = if (enablePlacementRewards) "Placement Pool: $totalPlacementAc AC (₹${totalPlacementAc / 10})" else "Placement Rewards: Disabled", color = StatusSuccess, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }

                                if (enablePlacementRewards) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Placements: " + placementRewardsList.sortedBy { it.rank }.joinToString(" • ") { "${it.rank}st: ${it.amountAcStr} AC" },
                                        color = TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }

                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Reg Opens: ${DateTimeUtils.formatDateTimeIST(regOpenMillis)}",
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = "Reg Closes: ${DateTimeUtils.formatDateTimeIST(regCloseMillis)}",
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = "Tournament Start: ${DateTimeUtils.formatDateTimeIST(tournamentStartMillis)}",
                                    color = ElectricCyan,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )

                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = if (enablePerKill) "Per-Kill: ${perKillAmountStr} AC per kill (Cap: ${perKillCapStr} kills)" else "Per-Kill: Disabled",
                                    color = if (enablePerKill) FlameYellow else TextTertiary,
                                    fontSize = 11.sp
                                )

                                Spacer(modifier = Modifier.height(8.dp))
                                Text(text = "Scheduled Matches:", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 11.sp)
                                draftMatches.forEach { m ->
                                    val timeIST = DateTimeUtils.formatDateTimeIST(m.startTimeMillis)
                                    Text(text = "• ${m.name} (${m.mapName}) — $timeIST", color = TextSecondary, fontSize = 11.sp)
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
                        Button(
                            onClick = { currentSection-- },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = CardElevated)
                        ) {
                            Text("BACK", color = TextSecondary)
                        }
                    }

                    if (currentSection < sectionTitles.size - 1) {
                        Button(
                            onClick = { currentSection++ },
                            modifier = Modifier.weight(1f).testTag("btn_create_tour_next"),
                            colors = ButtonDefaults.buttonColors(containerColor = FireOrange)
                        ) {
                            Text("NEXT", fontWeight = FontWeight.Bold, color = VoidBlack)
                        }
                    } else {
                        Button(
                            onClick = {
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

                                val tourId = UUID.randomUUID().toString()
                                val fee = entryFeeStr.toDoubleOrNull() ?: 0.0
                                val slots = maxSlotsStr.toIntOrNull() ?: 12
                                val perKillAcInt = if (enablePerKill) maxOf(0, perKillAmountStr.toIntOrNull() ?: 20) else 0
                                val perKillCapInt = maxOf(1, perKillCapStr.toIntOrNull() ?: 20)

                                val placementsMap = if (enablePlacementRewards) {
                                    placementRewardsList.associate { it.rank to maxOf(0, it.amountAcStr.toIntOrNull() ?: 0) }
                                } else {
                                    emptyMap()
                                }

                                val rewardConfig = TournamentRewardConfig(
                                    enablePlacementRewards = enablePlacementRewards,
                                    placementRewards = placementsMap,
                                    enablePerKillReward = enablePerKill,
                                    perKillAc = perKillAcInt,
                                    maxEligibleKillsCap = perKillCapInt,
                                    notes = rewardNotes
                                )
                                val rewardNotesJson = rewardConfig.toJsonString()
                                val totalPrizePoolInr = (rewardConfig.totalPlacementLiabilityAc.toDouble() / 10.0)
                                val firstPrizeInr = ((placementsMap[1] ?: 0).toDouble() / 10.0)
                                val secondPrizeInr = ((placementsMap[2] ?: 0).toDouble() / 10.0)

                                val createdTournament = TournamentEntity(
                                    id = tourId,
                                    name = name.trim().ifBlank { "Revora Custom Tournament" },
                                    game = gameName,
                                    mode = mode.uppercase(),
                                    mapName = defaultMap.trim().ifBlank { "Bermuda" },
                                    entryFee = fee,
                                    prizePool = totalPrizePoolInr,
                                    firstPrize = firstPrizeInr,
                                    secondPrize = secondPrizeInr,
                                    perKillPrize = (perKillAcInt.toDouble() / 10.0),
                                    maxSlots = slots,
                                    registeredSlots = 0,
                                    status = "REGISTRATION_OPEN",
                                    matchTimeMillis = matchTime,
                                    registrationDeadlineMillis = regCloseMillis,
                                    registrationOpenMillis = regOpenMillis,
                                    rules = rules,
                                    format = format,
                                    roomId = initialRoomId.ifBlank { null },
                                    roomPassword = initialRoomPassword.ifBlank { null },
                                    roomReleased = publishRoomImmediately && initialRoomId.isNotBlank(),
                                    organizerName = "Revora Organizer",
                                    organizerId = "org_verified",
                                    description = description,
                                    refundPolicy = refundPolicy,
                                    bannerUrl = bannerUrl.trim(),
                                    enablePerKillReward = enablePerKill,
                                    rewardPerKill = (perKillAcInt.toDouble() / 10.0),
                                    rewardScope = perKillScope,
                                    rewardCapKills = perKillCapInt,
                                    rewardNotes = rewardNotesJson
                                )

                                val createdMatches = draftMatches.map { dm ->
                                    val mStartTime = dm.startTimeMillis
                                    TournamentMatchEntity(
                                        id = UUID.randomUUID().toString(),
                                        tournamentId = tourId,
                                        matchNumber = dm.matchNumber,
                                        roundNumber = dm.roundNumber,
                                        name = dm.name,
                                        mapName = dm.mapName,
                                        matchDateMillis = mStartTime,
                                        startTimeMillis = mStartTime,
                                        expectedEndTimeMillis = mStartTime + (dm.durationMinutes * 60_000L),
                                        checkInDeadlineMillis = mStartTime - (15 * 60_000L),
                                        status = "SCHEDULED",
                                        notes = dm.notes,
                                        roomId = if (publishRoomImmediately) initialRoomId else null,
                                        roomPassword = if (publishRoomImmediately) initialRoomPassword else null,
                                        roomCreationStatus = if (initialRoomId.isNotBlank()) "CREATED" else "PENDING",
                                        roomOpeningTimeMillis = mStartTime - (15 * 60_000L),
                                        isRoomPublished = publishRoomImmediately,
                                        overridePerKill = dm.overridePerKill,
                                        matchRewardPerKill = dm.matchPerKillReward
                                    )
                                }

                                onCreate(createdTournament, createdMatches)
                            },
                            modifier = Modifier.weight(1f).testTag("btn_submit_create_tournament"),
                            colors = ButtonDefaults.buttonColors(containerColor = FireOrange)
                        ) {
                            Text("PUBLISH TOURNAMENT", fontWeight = FontWeight.Black, color = VoidBlack)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SchedulePickerRow(
    label: String,
    valueText: String,
    testTag: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag(testTag),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(1.dp, OutlineBorder),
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
                        color = TextSecondary,
                        fontSize = 10.sp
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                )
            }
            OutlinedButton(
                onClick = onClick,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = FireOrange),
                border = BorderStroke(1.dp, FireOrange.copy(alpha = 0.7f)),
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
