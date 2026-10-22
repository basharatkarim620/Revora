package com.example.util

/**
 * Safe, backward-compatible serializer and parser for Solo, Duo, and Squad tournament rosters
 * stored in the `registrations.contact_phone` (`teammateIgnList`) field.
 *
 * Safeguards:
 * 1. Strips delimiter characters (`|`, `;`, `,`, `~`, `:`, `=`, `[`, `]`, control chars) from player inputs
 *    so user-supplied IGNs cannot corrupt roster parsing.
 * 2. Preserves genuine contact phone numbers (e.g. "+919876543210" or "9876543210") as `contactPhone`
 *    instead of overwriting or misinterpreting them as teammate IGNs.
 * 3. Preserves legacy comma-separated teammate lists ("P1 (Captain): Alpha (UID: 111), P2: Bravo (UID: 222)")
 *    from earlier app versions.
 * 4. Enforces strict field-length caps (<= 320 chars) so payloads never exceed database or UI limits.
 */
object RosterCodec {

    private const val MAX_IGN_LENGTH = 24
    private const val MAX_UID_LENGTH = 14
    const val MAX_SERIALIZED_LENGTH = 320

    private val PHONE_ONLY_REGEX = Regex("""^\+?[0-9\-\s()]{8,16}$""")
    private val STRUCTURED_ENTRY_REGEX = Regex(
        """^(Captain|P1|P2|P3|P4|Partner|Teammate\s*\d*)\s*:\s*(.+?)\s*\[UID:\s*([0-9]{5,14})]$""",
        RegexOption.IGNORE_CASE
    )
    private val LEGACY_PAREN_ENTRY_REGEX = Regex(
        """^(?:P\d+(?:\s*\(Captain\))?|Captain|Partner|Player\s*\d+)\s*:\s*(.+?)\s*\(UID:\s*([0-9A-Za-z_-]+)\)$""",
        RegexOption.IGNORE_CASE
    )

    data class ParticipantEntry(
        val slotIndex: Int,
        val ign: String,
        val uid: String,
        val isCaptain: Boolean = slotIndex == 1
    )

    data class ParticipantSlot(
        val roleLabel: String,
        val ign: String,
        val uid: String,
        val isCaptain: Boolean
    )

    data class DecodedRoster(
        val mode: String = "SOLO",
        val participants: List<ParticipantSlot>,
        val contactPhone: String = "",
        val legacyTeammatesSummary: String? = null
    ) {
        val captain: ParticipantSlot
            get() = participants.firstOrNull { it.isCaptain }
                ?: participants.firstOrNull()
                ?: ParticipantSlot(roleLabel = "Captain", ign = "Player", uid = "", isCaptain = true)

        val teammates: List<ParticipantSlot>
            get() = if (participants.size > 1) participants.drop(1) else emptyList()

        fun toCompactSummary(): String {
            val parts = mutableListOf<String>()
            if (participants.isNotEmpty()) {
                parts.add(
                    participants.joinToString(" | ") { slot ->
                        if (slot.uid.isNotBlank()) {
                            "${slot.roleLabel}: ${slot.ign} [UID: ${slot.uid}]"
                        } else {
                            "${slot.roleLabel}: ${slot.ign}"
                        }
                    }
                )
            }
            if (!legacyTeammatesSummary.isNullOrBlank()) {
                parts.add("Teammates: $legacyTeammatesSummary")
            }
            if (contactPhone.isNotBlank()) {
                parts.add("Contact: $contactPhone")
            }
            return parts.joinToString(" • ")
        }

        fun toDisplaySummary(): String = toCompactSummary()
    }

    fun isValidUid(uid: String): Boolean {
        val clean = uid.trim()
        return clean.length in 5..MAX_UID_LENGTH && clean.all { it.isDigit() }
    }

    fun sanitizeToken(raw: String): String = sanitizeIgn(raw)

    fun sanitizeIgn(rawIgn: String): String {
        return rawIgn
            .replace("|", "")
            .replace(";", "")
            .replace(",", "")
            .replace("~", "")
            .replace(":", "")
            .replace("=", "")
            .replace("[", "(")
            .replace("]", ")")
            .replace(Regex("""[\r\n\t]+"""), " ")
            .trim()
            .take(MAX_IGN_LENGTH)
    }

    fun sanitizeUid(rawUid: String): String {
        return rawUid.filter { it.isDigit() }.take(MAX_UID_LENGTH)
    }

    fun sanitizePhone(rawPhone: String): String {
        return rawPhone
            .replace("|", "")
            .replace(";", "")
            .trim()
            .take(16)
    }

    fun encodeRoster(
        mode: String,
        p1Ign: String,
        p1Uid: String,
        p2Ign: String = "",
        p2Uid: String = "",
        p3Ign: String = "",
        p3Uid: String = "",
        p4Ign: String = "",
        p4Uid: String = "",
        contactPhone: String = ""
    ): String {
        val entries = mutableListOf<ParticipantEntry>()
        entries.add(ParticipantEntry(1, p1Ign, p1Uid, isCaptain = true))
        when (mode.uppercase()) {
            "DUO" -> {
                if (p2Ign.isNotBlank() && p2Uid.isNotBlank()) {
                    entries.add(ParticipantEntry(2, p2Ign, p2Uid, isCaptain = false))
                }
            }
            "SQUAD" -> {
                if (p2Ign.isNotBlank() && p2Uid.isNotBlank()) {
                    entries.add(ParticipantEntry(2, p2Ign, p2Uid, isCaptain = false))
                }
                if (p3Ign.isNotBlank() && p3Uid.isNotBlank()) {
                    entries.add(ParticipantEntry(3, p3Ign, p3Uid, isCaptain = false))
                }
                if (p4Ign.isNotBlank() && p4Uid.isNotBlank()) {
                    entries.add(ParticipantEntry(4, p4Ign, p4Uid, isCaptain = false))
                }
            }
        }
        return encodeRoster(mode = mode, contactPhone = contactPhone, participants = entries)
    }

    fun encodeRoster(
        mode: String,
        contactPhone: String = "",
        participants: List<ParticipantEntry>
    ): String {
        val normalizedMode = mode.uppercase().ifBlank { "SOLO" }
        val segments = mutableListOf<String>()
        segments.add("Mode: $normalizedMode")

        participants.forEachIndexed { idx, entry ->
            val cleanIgn = sanitizeIgn(entry.ign)
            val cleanUid = sanitizeUid(entry.uid)
            if (cleanIgn.isNotBlank()) {
                val roleLabel = if (idx == 0 || entry.isCaptain) "Captain" else "P${idx + 1}"
                segments.add("$roleLabel: $cleanIgn [UID: $cleanUid]")
            }
        }

        val cleanPhone = sanitizePhone(contactPhone)
        if (cleanPhone.isNotBlank() && PHONE_ONLY_REGEX.matches(cleanPhone)) {
            segments.add("Phone: $cleanPhone")
        }

        return segments.joinToString(" | ").take(MAX_SERIALIZED_LENGTH)
    }

    fun decodeRoster(
        rawContactPhone: String = "",
        fallbackCaptainIgn: String = "",
        fallbackCaptainUid: String = "",
        fallbackMode: String = "SOLO",
        rawPayload: String? = null,
        captainIgn: String? = null,
        captainUid: String? = null
    ): DecodedRoster {
        val effectiveRaw = (rawPayload ?: rawContactPhone).trim()
        val effectiveCapIgn = (captainIgn ?: fallbackCaptainIgn).trim()
        val effectiveCapUid = (captainUid ?: fallbackCaptainUid).trim()

        val captainFallback = if (effectiveCapIgn.isNotBlank()) {
            ParticipantSlot(
                roleLabel = "Captain",
                ign = sanitizeIgn(effectiveCapIgn),
                uid = sanitizeUid(effectiveCapUid),
                isCaptain = true
            )
        } else null

        if (effectiveRaw.isEmpty()) {
            return DecodedRoster(
                mode = fallbackMode.uppercase(),
                participants = listOfNotNull(captainFallback),
                contactPhone = ""
            )
        }

        // Case 1: Legacy plain phone number stored in contact_phone
        if (PHONE_ONLY_REGEX.matches(effectiveRaw)) {
            return DecodedRoster(
                mode = fallbackMode.uppercase(),
                participants = listOfNotNull(captainFallback),
                contactPhone = effectiveRaw
            )
        }

        // Case 2: Structured pipe-delimited roster ("Mode: SQUAD | Captain: ... [UID: ...] | P2: ...")
        if (effectiveRaw.contains("[UID:", ignoreCase = true) || effectiveRaw.contains("|")) {
            val parts = effectiveRaw.split("|").map { it.trim() }.filter { it.isNotEmpty() }
            val parsedParticipants = mutableListOf<ParticipantSlot>()
            var extractedPhone = ""
            var parsedMode = fallbackMode.uppercase()
            val unparsedExtras = mutableListOf<String>()

            for (part in parts) {
                if (part.startsWith("Mode:", ignoreCase = true)) {
                    val m = part.substringAfter(":").trim().uppercase()
                    if (m.isNotBlank()) parsedMode = m
                    continue
                }
                if (part.startsWith("Phone:", ignoreCase = true)) {
                    val ph = part.substringAfter(":").trim()
                    if (ph.isNotEmpty()) extractedPhone = ph
                    continue
                }
                val match = STRUCTURED_ENTRY_REGEX.matchEntire(part)
                if (match != null) {
                    val rawRole = match.groupValues[1].trim()
                    val ign = match.groupValues[2].trim()
                    val uid = match.groupValues[3].trim()
                    val isCap = parsedParticipants.isEmpty() ||
                        rawRole.equals("Captain", ignoreCase = true) ||
                        rawRole.equals("P1", ignoreCase = true)
                    val normalizedRole = if (isCap) "Captain" else rawRole.uppercase()
                    parsedParticipants.add(
                        ParticipantSlot(
                            roleLabel = normalizedRole,
                            ign = ign,
                            uid = uid,
                            isCaptain = isCap
                        )
                    )
                } else if (PHONE_ONLY_REGEX.matches(part)) {
                    extractedPhone = part
                } else {
                    unparsedExtras.add(part)
                }
            }

            if (parsedParticipants.isEmpty() && captainFallback != null) {
                parsedParticipants.add(captainFallback)
            }

            val inferredMode = when {
                parsedMode.isNotBlank() && parsedMode != "SOLO" -> parsedMode
                parsedParticipants.size >= 3 -> "SQUAD"
                parsedParticipants.size == 2 -> "DUO"
                else -> parsedMode.ifBlank { "SOLO" }
            }

            return DecodedRoster(
                mode = inferredMode,
                participants = parsedParticipants,
                contactPhone = extractedPhone,
                legacyTeammatesSummary = unparsedExtras.takeIf { it.isNotEmpty() }?.joinToString(", ")
            )
        }

        // Case 3: Legacy comma-separated "P1 (Captain): Alpha (UID: 111111), P2: Bravo (UID: 222222)"
        if (effectiveRaw.contains("(UID:", ignoreCase = true)) {
            val commaParts = effectiveRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            val parsedLegacy = mutableListOf<ParticipantSlot>()
            for ((index, token) in commaParts.withIndex()) {
                val m = LEGACY_PAREN_ENTRY_REGEX.matchEntire(token)
                if (m != null) {
                    val isCap = index == 0 || token.contains("Captain", ignoreCase = true)
                    parsedLegacy.add(
                        ParticipantSlot(
                            roleLabel = if (isCap) "Captain" else "P${index + 1}",
                            ign = sanitizeIgn(m.groupValues[1]),
                            uid = sanitizeUid(m.groupValues[2]),
                            isCaptain = isCap
                        )
                    )
                }
            }
            if (parsedLegacy.isNotEmpty()) {
                val inferredMode = when {
                    parsedLegacy.size >= 3 -> "SQUAD"
                    parsedLegacy.size == 2 -> "DUO"
                    else -> fallbackMode.uppercase()
                }
                return DecodedRoster(
                    mode = inferredMode,
                    participants = parsedLegacy,
                    contactPhone = "",
                    legacyTeammatesSummary = effectiveRaw
                )
            }
        }

        // Case 4: Legacy free-text teammate IGN list
        return DecodedRoster(
            mode = fallbackMode.uppercase(),
            participants = listOfNotNull(captainFallback),
            contactPhone = "",
            legacyTeammatesSummary = effectiveRaw
        )
    }
}
