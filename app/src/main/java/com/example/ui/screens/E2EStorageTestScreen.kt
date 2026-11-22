package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Http
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.supabase.E2EStorageTestReport
import com.example.data.remote.supabase.E2EStorageTestStage
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.viewmodel.ArenaXViewModel

/**
 * Developer-only diagnostic screen to perform and monitor live HTTP uploads and downloads
 * through E2E Object Storage via Supabase Edge Function `revora-media`.
 *
 * Enforces:
 * - Existing authenticated Supabase session.
 * - Calling deployed Edge Function `POST /functions/v1/revora-media` with `{"action":"create_test_urls"}`.
 * - HTTP PUT upload with exact `required_upload_content_type`.
 * - HTTP GET download from `download_url`.
 * - Byte-for-byte content verification.
 * - Masking of all signed URLs, tokens, and query signatures.
 */
@Composable
fun E2EStorageTestScreen(
    viewModel: ArenaXViewModel,
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    val appColors = LocalAppColors.current
    val isRunning by viewModel.e2eStorageTestRunning.collectAsState()
    val report by viewModel.e2eStorageTestReport.collectAsState()

    Scaffold(
        topBar = {
            Surface(
                color = appColors.surface,
                border = BorderStroke(1.dp, appColors.border)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("btn_close_e2e_storage_test")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = appColors.textPrimary
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "E2E Object Storage Test",
                                    fontWeight = FontWeight.Black,
                                    fontSize = 16.sp,
                                    color = appColors.textPrimary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(appColors.primaryAction.copy(alpha = 0.15f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "DEV ONLY",
                                        color = appColors.primaryAction,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }
                            Text(
                                text = "Live connection, presigned upload & download verification",
                                fontSize = 11.sp,
                                color = appColors.textSecondary
                            )
                        }
                    }
                }
            }
        },
        containerColor = appColors.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(vertical = 16.dp)
        ) {
            // TARGET INFRASTRUCTURE CARD
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = appColors.surface),
                    border = BorderStroke(1.dp, appColors.border),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Settings, contentDescription = null, tint = appColors.primaryAction, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("TARGET INFRASTRUCTURE", fontWeight = FontWeight.Black, fontSize = 12.sp, color = appColors.textPrimary)
                        }

                        TargetInfoRow(label = "Supabase Project", value = SupabaseConfig.supabaseUrl.substringAfter("https://").substringBefore("."))
                        TargetInfoRow(label = "Edge Function", value = "/functions/v1/${SupabaseConfig.REVORA_MEDIA_EDGE_FUNCTION} (JWT Auth)")
                        TargetInfoRow(label = "Target Bucket", value = SupabaseConfig.E2E_PRODUCTION_MEDIA_BUCKET)
                        TargetInfoRow(label = "Storage Region", value = SupabaseConfig.E2E_OBJECT_STORAGE_REGION)
                        TargetInfoRow(label = "S3 Endpoint", value = SupabaseConfig.E2E_OBJECT_STORAGE_ENDPOINT)
                        TargetInfoRow(label = "Action Contract", value = "{\"action\": \"${SupabaseConfig.REVORA_MEDIA_ACTION_CREATE_TEST_URLS}\"}")
                    }
                }
            }

            // ACTION CONTROL CARD
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = appColors.surface),
                    border = BorderStroke(1.dp, appColors.border),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "LIVE CONNECTION RUNNER",
                            fontWeight = FontWeight.Black,
                            fontSize = 12.sp,
                            color = appColors.textPrimary
                        )
                        Text(
                            text = "This test requests temporary presigned test URLs from revora-media, uploads a unique cryptographic nonce via HTTP PUT with the exact required Content-Type, downloads it via HTTP GET, and verifies 100% byte integrity.",
                            fontSize = 11.sp,
                            color = appColors.textSecondary,
                            lineHeight = 16.sp
                        )

                        Button(
                            onClick = { viewModel.triggerE2EStorageLiveTest() },
                            enabled = !isRunning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("btn_run_e2e_storage_test"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = appColors.primaryAction,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            if (isRunning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("EXECUTING LIVE TEST...", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            } else {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("RUN E2E STORAGE LIVE TEST", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }

            // OVERALL RESULT BANNER (when test has run)
            report?.let { r ->
                item {
                    val bannerBg = if (r.isSuccess) StatusSuccess.copy(alpha = 0.12f) else StatusError.copy(alpha = 0.12f)
                    val bannerBorder = if (r.isSuccess) StatusSuccess else StatusError
                    val icon = if (r.isSuccess) Icons.Default.CheckCircle else Icons.Default.Error
                    val title = if (r.isSuccess) "OVERALL STATUS: SUCCESS" else "OVERALL STATUS: FAILURE"

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("e2e_storage_test_result_banner"),
                        colors = CardDefaults.cardColors(containerColor = bannerBg),
                        border = BorderStroke(1.5.dp, bannerBorder),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(icon, contentDescription = null, tint = bannerBorder, modifier = Modifier.size(24.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = title,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 15.sp,
                                    color = bannerBorder
                                )
                            }
                            Text(
                                text = if (r.isSuccess) {
                                    "Successfully generated presigned URLs, uploaded ${r.uploadedBytes} bytes via HTTP PUT to E2E storage, downloaded ${r.downloadedBytes} bytes via HTTP GET, and confirmed byte integrity in ${r.durationMs}ms."
                                } else {
                                    "E2E Storage test encountered a failure in ${r.durationMs}ms. Cause: ${r.errorMessage ?: "Check stage details below."}"
                                },
                                fontSize = 12.sp,
                                color = appColors.textPrimary
                            )
                        }
                    }
                }

                // TEST DETAILS & SUMMARY
                if (r.objectKey.isNotBlank()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = appColors.surface),
                            border = BorderStroke(1.dp, appColors.border),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("TRANSACTION ARTIFACTS", fontWeight = FontWeight.Black, fontSize = 12.sp, color = appColors.textPrimary)
                                TargetInfoRow(label = "Object Key", value = r.objectKey)
                                TargetInfoRow(label = "Masked Upload URL", value = r.maskedUploadUrl)
                                TargetInfoRow(label = "Masked Download URL", value = r.maskedDownloadUrl)
                                TargetInfoRow(label = "Payload Uploaded", value = "${r.uploadedBytes} bytes")
                                TargetInfoRow(label = "Payload Downloaded", value = "${r.downloadedBytes} bytes")
                            }
                        }
                    }
                }

                // STAGE-BY-STAGE EXECUTION BREAKDOWN
                item {
                    Text(
                        text = "TEST EXECUTION STAGES (${r.stages.size})",
                        fontWeight = FontWeight.Black,
                        fontSize = 13.sp,
                        color = appColors.textPrimary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                items(r.stages) { stage ->
                    StageCard(stage = stage)
                }
            }
        }
    }
}

@Composable
private fun StageCard(stage: E2EStorageTestStage) {
    val appColors = LocalAppColors.current
    val statusColor = if (stage.success) StatusSuccess else StatusError
    val icon = when (stage.stageNumber) {
        1 -> Icons.Default.Security
        2 -> Icons.Default.Http
        3 -> Icons.Default.CloudUpload
        4 -> Icons.Default.CloudDownload
        else -> Icons.Default.VerifiedUser
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stage_card_${stage.stageNumber}"),
        colors = CardDefaults.cardColors(containerColor = appColors.surface),
        border = BorderStroke(1.dp, if (stage.success) appColors.border else statusColor.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(statusColor.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = statusColor, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Stage ${stage.stageNumber}: ${stage.name}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = appColors.textPrimary
                        )
                        Text(
                            text = stage.summary,
                            fontSize = 11.sp,
                            color = statusColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (stage.httpStatusCode > 0) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (stage.success) StatusSuccess.copy(alpha = 0.15f) else StatusError.copy(alpha = 0.15f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "HTTP ${stage.httpStatusCode}",
                            color = if (stage.success) StatusSuccess else StatusError,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }

            if (stage.details.isNotBlank()) {
                Surface(
                    color = appColors.background,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(0.5.dp, appColors.border)
                ) {
                    Text(
                        text = stage.details,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = appColors.textSecondary,
                        lineHeight = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun TargetInfoRow(label: String, value: String) {
    val appColors = LocalAppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = appColors.textSecondary,
            modifier = Modifier.width(120.dp)
        )
        Text(
            text = value,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = appColors.textPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}
