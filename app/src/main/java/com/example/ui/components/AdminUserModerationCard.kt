package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.remote.SupabaseClientProvider
import com.example.data.remote.SupabaseConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private data class ModerationPlayer(
    val id: String,
    val fullName: String,
    val ign: String,
    val role: String
)

private object UserModerationApi {
    private val http = OkHttpClient.Builder()
        .callTimeout(30, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val functionUrl =
        "${SupabaseConfig.supabaseUrl}/functions/v1/revora-user-moderation"

    private suspend fun accessToken(): String = withContext(Dispatchers.IO) {
        SupabaseClientProvider.client.auth.currentSessionOrNull()?.accessToken
            ?.takeIf { it.isNotBlank() }
            ?: error("Your session has expired. Sign in again.")
    }

    private fun request(url: String, token: String, method: String, body: String? = null): JSONObject {
        val builder = Request.Builder()
            .url(url)
            .header("apikey", SupabaseConfig.supabaseAnonKey)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
        if (method == "POST") {
            builder.post((body ?: "{}").toRequestBody(jsonType))
        } else {
            builder.get()
        }
        http.newCall(builder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            val result = runCatching { JSONObject(text) }.getOrElse { JSONObject() }
            if (!response.isSuccessful) {
                error(result.optString("error").ifBlank { "Request failed (HTTP ${response.code})." })
            }
            return result
        }
    }

    suspend fun loadPlayers(): List<ModerationPlayer> = withContext(Dispatchers.IO) {
        val token = accessToken()
        val url = "${SupabaseConfig.supabaseUrl}/rest/v1/users" +
            "?select=id,full_name,free_fire_ign,role&order=full_name.asc&limit=200"
        val request = Request.Builder()
            .url(url)
            .header("apikey", SupabaseConfig.supabaseAnonKey)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .get()
            .build()
        http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = runCatching { JSONObject(text).optString("message") }.getOrDefault("")
                error(message.ifBlank { "Could not load players (HTTP ${response.code})." })
            }
            val rows = JSONArray(text)
            buildList {
                for (i in 0 until rows.length()) {
                    val row = rows.optJSONObject(i) ?: continue
                    val role = row.optString("role", "PLAYER")
                    if (role == "ADMIN") continue
                    add(
                        ModerationPlayer(
                            id = row.optString("id"),
                            fullName = row.optString("full_name").ifBlank { "Player" },
                            ign = row.optString("free_fire_ign"),
                            role = role
                        )
                    )
                }
            }
        }
    }

    suspend fun moderate(
        action: String,
        targetId: String,
        reason: String,
        permanent: Boolean = false,
        durationMinutes: Int? = null
    ): JSONObject = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("action", action)
            .put("target_user_id", targetId)
            .put("reason", reason)
        if (action == "ban") {
            body.put("permanent", permanent)
            if (!permanent) body.put("duration_minutes", durationMinutes)
        }
        request(functionUrl, accessToken(), "POST", body.toString())
    }

    suspend fun history(targetId: String): JSONArray = withContext(Dispatchers.IO) {
        request(
            functionUrl,
            accessToken(),
            "POST",
            JSONObject()
                .put("action", "history")
                .put("target_user_id", targetId)
                .put("limit", 20)
                .toString()
        ).optJSONArray("history") ?: JSONArray()
    }
}

@Composable
fun AdminUserModerationCard(isAdmin: Boolean) {
    if (!isAdmin) return

    val scope = rememberCoroutineScope()
    val durations = listOf("1 hour" to 60, "24 hours" to 1440, "7 days" to 10080, "30 days" to 43200, "365 days" to 525600)
    var players by remember { mutableStateOf<List<ModerationPlayer>>(emptyList()) }
    var selectedPlayer by remember { mutableStateOf<ModerationPlayer?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }
    var duration by remember { mutableStateOf(durations[1]) }
    var permanent by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf<List<String>>(emptyList()) }
    var confirmAction by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        loading = true
        runCatching { UserModerationApi.loadPlayers() }
            .onSuccess { players = it }
            .onFailure {
                message = it.message ?: "Could not load players."
                isError = true
            }
        loading = false
    }

    fun runAction(action: String) {
        val player = selectedPlayer ?: return
        loading = true
        message = null
        scope.launch {
            runCatching {
                when (action) {
                    "history" -> UserModerationApi.history(player.id)
                    else -> UserModerationApi.moderate(
                        action = action,
                        targetId = player.id,
                        reason = reason.trim(),
                        permanent = permanent,
                        durationMinutes = duration.second
                    )
                }
            }.onSuccess { result ->
                if (action == "history") {
                    history = (0 until result.length()).mapNotNull { index ->
                        result.optJSONObject(index)?.let { item ->
                            listOf(
                                item.optString("action"),
                                item.optString("duration"),
                                item.optString("reason"),
                                item.optString("created_at")
                            ).filter { it.isNotBlank() }.joinToString(" • ")
                        }
                    }
                    message = if (history.isEmpty()) "No moderation history for this player." else "Moderation history loaded."
                } else {
                    message = result.optString("message").ifBlank {
                        if (action == "unban") "Ban lifted." else "Ban applied."
                    }
                    if (action == "unban" || action == "ban") {
                        reason = ""
                        scope.launch {
                            runCatching { UserModerationApi.history(player.id) }
                                .onSuccess { rows ->
                                    history = (0 until rows.length()).mapNotNull { index ->
                                        rows.optJSONObject(index)?.let { item ->
                                            listOf(item.optString("action"), item.optString("duration"), item.optString("reason"), item.optString("created_at"))
                                                .filter { it.isNotBlank() }.joinToString(" • ")
                                        }
                                    }
                                }
                        }
                    }
                }
                isError = false
            }.onFailure {
                message = it.message ?: "Moderation request failed."
                isError = true
            }
            loading = false
            confirmAction = null
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("PLAYER MODERATION", style = MaterialTheme.typography.titleMedium)
            Text(
                "Ban and unban player accounts. Each action is checked by Supabase against your ADMIN role and recorded in moderation history.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.fillMaxWidth(),
                enabled = !loading
            ) {
                Text(selectedPlayer?.let { "${it.fullName}${if (it.ign.isNotBlank()) " • ${it.ign}" else ""}" } ?: "Select a player")
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                players.forEach { player ->
                    DropdownMenuItem(
                        text = { Text("${player.fullName}${if (player.ign.isNotBlank()) " • ${player.ign}" else ""}") },
                        onClick = {
                            selectedPlayer = player
                            history = emptyList()
                            message = null
                            menuExpanded = false
                        }
                    )
                }
                if (players.isEmpty() && !loading) {
                    DropdownMenuItem(text = { Text("No players available") }, onClick = { menuExpanded = false })
                }
            }

            if (selectedPlayer != null) {
                Text("Player ID: ${selectedPlayer!!.id}", style = MaterialTheme.typography.labelSmall)
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it.take(500) },
                    label = { Text("Reason (required for bans)") },
                    supportingText = { Text("${reason.length}/500 characters; ban reasons need at least 5.") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 4,
                    enabled = !loading
                )

                Text("Temporary ban duration", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    durations.take(3).forEach { option ->
                        FilterChip(
                            selected = duration == option && !permanent,
                            onClick = { duration = option; permanent = false },
                            label = { Text(option.first) },
                            enabled = !loading
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    durations.drop(3).forEach { option ->
                        FilterChip(
                            selected = duration == option && !permanent,
                            onClick = { duration = option; permanent = false },
                            label = { Text(option.first) },
                            enabled = !loading
                        )
                    }
                    FilterChip(
                        selected = permanent,
                        onClick = { permanent = true },
                        label = { Text("Permanent") },
                        enabled = !loading
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { confirmAction = "ban" },
                        enabled = !loading && reason.trim().length in 5..500
                    ) { Text(if (permanent) "Permanent ban" else "Temporary ban") }
                    OutlinedButton(
                        onClick = { confirmAction = "unban" },
                        enabled = !loading
                    ) { Text("Unban") }
                }
                TextButton(
                    onClick = { runAction("history") },
                    enabled = !loading
                ) { Text("Refresh moderation history") }
            }

            if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            message?.let {
                Text(
                    it,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            history.take(8).forEach { entry ->
                Text(entry, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    confirmAction?.let { action ->
        val player = selectedPlayer
        if (player != null) {
            val description = if (action == "unban") {
                "Lift the ban for ${player.fullName}?"
            } else {
                val term = if (permanent) "permanently" else "for ${duration.first}"
                "Ban ${player.fullName} $term for: ${reason.trim()}"
            }
            AlertDialog(
                onDismissRequest = { if (!loading) confirmAction = null },
                title = { Text(if (action == "unban") "Confirm unban" else "Confirm ban") },
                text = { Text(description) },
                confirmButton = {
                    TextButton(onClick = { runAction(action) }, enabled = !loading) {
                        Text(if (action == "unban") "Unban" else "Confirm ban")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmAction = null }, enabled = !loading) { Text("Cancel") }
                }
            )
        }
    }
}
