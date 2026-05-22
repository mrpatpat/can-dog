package com.mrpatpat.can_dog

data class AiScopeSettings(
    val canIdText: String,
    val matchBytes: List<String>,
    val valueOffsetText: String,
    val valueLengthText: String,
    val signed: Boolean,
    val littleEndian: Boolean,
    val scaleText: String,
    val addText: String,
)

data class AiScopeSuggestion(
    val canIdText: String,
    val matchBytes: List<String>,
    val valueOffsetText: String,
    val valueLengthText: String,
    val signed: Boolean,
    val littleEndian: Boolean,
    val scaleText: String,
    val addText: String,
    val confidence: Double?,
    val label: String?,
)

data class AiParseResult(
    val suggestion: AiScopeSuggestion?,
    val error: String?,
)

fun buildAiScopePrompt(
    userIdea: String,
    listFilterText: String,
    selectedBitrateLabel: String,
    currentScope: AiScopeSettings,
    aggregateFrames: List<AggregateCanFrame>,
    frames: List<CanFrame>,
    maxRows: Int = 300,
): String {
    val recentFrames = frames.takeLast(maxRows)
    val scopeCanId = parseCanId(currentScope.canIdText)
    val focusedFrames = if (scopeCanId == null) {
        emptyList()
    } else {
        frames.filter { it.id == scopeCanId }.takeLast(maxRows)
    }
    val aggregateRows = aggregateFrames.take(200)

    return buildString {
        appendLine("You are helping reverse engineer CAN bus signals.")
        appendLine("Goal: propose a scope decode setting for can-dog.")
        appendLine()
        appendLine("User idea / observation:")
        appendLine(userIdea.ifBlank { "-" })
        appendLine()
        appendLine("Current app context:")
        appendLine("bitrate=$selectedBitrateLabel")
        appendLine("list_filter=${listFilterText.ifBlank { "all" }}")
        appendLine("scope_can_id=${currentScope.canIdText.ifBlank { "-" }}")
        appendLine("scope_match_bytes=${formatMatchBytes(currentScope.matchBytes)}")
        appendLine("scope_value_offset=${currentScope.valueOffsetText.ifBlank { "-" }}")
        appendLine("scope_value_length=${currentScope.valueLengthText.ifBlank { "-" }}")
        appendLine("scope_signed=${currentScope.signed}")
        appendLine("scope_endian=${if (currentScope.littleEndian) "little" else "big"}")
        appendLine("scope_scale=${currentScope.scaleText.ifBlank { "-" }}")
        appendLine("scope_add=${currentScope.addText.ifBlank { "-" }}")
        appendLine()
        appendLine("Aggregate CAN IDs:")
        appendLine("id,count,period_ms,dlc,latest_data")
        aggregateRows.forEach { row ->
            val frame = row.latestFrame
            appendLine("${frame.idText},${row.count},${row.periodMillis ?: "-"},${frame.dlc},${frame.dataText}")
        }
        appendLine()
        appendLine("Focused frames for current scope CAN ID, capped to $maxRows:")
        appendLine("time_ms,id,dlc,data,raw")
        focusedFrames.forEach { frame ->
            appendLine("${frame.timestampMillis},${frame.idText},${frame.dlc},${frame.dataText},${frame.rawLine}")
        }
        appendLine()
        appendLine("Recent raw frames, capped to $maxRows:")
        appendLine("time_ms,id,dlc,data,raw")
        recentFrames.forEach { frame ->
            appendLine("${frame.timestampMillis},${frame.idText},${frame.dlc},${frame.dataText},${frame.rawLine}")
        }
        appendLine()
        appendLine("Analyze possible signal encodings. Consider byte order, signedness, raw/10, raw/4, raw*0.25, offsets, byte swaps, and 1/2/3/4 byte candidates.")
        appendLine("Answer in exactly two separate messages:")
        appendLine("Message 1: only the machine-readable result block, with no extra text before or after it. This is the message I will copy back into can-dog.")
        appendLine("Prefer a single line with semicolon-separated fields so mobile clipboard apps preserve it reliably.")
        appendLine("If your client removes newlines, spaces between fields are acceptable too, but keep key=value pairs and the end marker.")
        appendLine("Message 2: the human-readable explanation, confidence reasoning, and any caveats.")
        appendLine("The machine-readable block MUST start with CAN_DOG_SCOPE_RESULT_V1 and MUST end with END_CAN_DOG_SCOPE_RESULT_V1.")
        appendLine("Do not omit the END_CAN_DOG_SCOPE_RESULT_V1 line. The app will reject the result without it.")
        appendLine("Use -- for wildcard match bytes. If unsure about a match byte, use --.")
        appendLine()
        appendLine("Required result block format:")
        appendLine("CAN_DOG_SCOPE_RESULT_V1; can_id=621; match_bytes=02 02 -- -- -- -- -- --; value_offset=2; value_length=2; signed=false; endian=big; scale=0.25; add=0; confidence=0.72; label=probable_rpm; END_CAN_DOG_SCOPE_RESULT_V1")
    }
}

fun parseAiScopeSuggestion(text: String): AiParseResult {
    val start = text.indexOf("CAN_DOG_SCOPE_RESULT_V1")
    val end = text.indexOf("END_CAN_DOG_SCOPE_RESULT_V1")
    if (start < 0 || end < 0 || end <= start) {
        return AiParseResult(null, "No CAN_DOG_SCOPE_RESULT_V1 block found")
    }

    val fields = parseAiFields(text.substring(start + "CAN_DOG_SCOPE_RESULT_V1".length, end))

    val canId = fields.firstValue("can_id", "can") ?: return AiParseResult(null, "Missing can_id")
    val parsedCanId = parseCanId(canId) ?: return AiParseResult(null, "Invalid can_id")
    val canIdText = parsedCanId.toString(16).uppercase()

    val matchBytes = parseAiMatchBytes(fields.firstValue("match_bytes", "match"))
        ?: return AiParseResult(null, "Invalid match_bytes")

    val valueOffset = fields.firstValue("value_offset", "offset")?.toIntOrNull()
        ?: return AiParseResult(null, "Invalid value_offset")
    val valueLength = fields.firstValue("value_length", "length", "len")?.toIntOrNull()
        ?: return AiParseResult(null, "Invalid value_length")
    if (valueOffset !in 0..7) return AiParseResult(null, "value_offset out of range")
    if (valueLength !in 1..8) return AiParseResult(null, "value_length out of range")
    if (valueOffset + valueLength > 8) {
        return AiParseResult(null, "value_offset + value_length exceeds 8")
    }

    val signed = when (fields.firstValue("signed")?.lowercase()) {
        "true" -> true
        "false" -> false
        else -> return AiParseResult(null, "Invalid signed")
    }
    val littleEndian = when (fields.firstValue("endian", "byte_order")?.lowercase()) {
        "little" -> true
        "big" -> false
        else -> return AiParseResult(null, "Invalid endian")
    }

    val scale = fields.firstValue("scale")?.toDoubleOrNull()
        ?: return AiParseResult(null, "Invalid scale")
    val add = fields.firstValue("add", "offset_add")?.toDoubleOrNull()
        ?: return AiParseResult(null, "Invalid add")
    val confidence = fields.firstValue("confidence")?.toDoubleOrNull()
    if (confidence != null && confidence !in 0.0..1.0) {
        return AiParseResult(null, "confidence out of range")
    }

    return AiParseResult(
        suggestion = AiScopeSuggestion(
            canIdText = canIdText,
            matchBytes = matchBytes,
            valueOffsetText = valueOffset.toString(),
            valueLengthText = valueLength.toString(),
            signed = signed,
            littleEndian = littleEndian,
            scaleText = compactDouble(scale),
            addText = compactDouble(add),
            confidence = confidence,
            label = fields.firstValue("label"),
        ),
        error = null,
    )
}

private fun normalizeAiScopeKey(key: String): String =
    key.trim()
        .lowercase()
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')

private fun Map<String, String>.firstValue(vararg keys: String): String? =
    keys.firstNotNullOfOrNull { this[normalizeAiScopeKey(it)] }

private fun parseAiFields(blockText: String): Map<String, String> {
    val cleaned = blockText
        .replace("`", " ")
        .replace(";", " ")
        .replace("\n", " ")
        .replace("\r", " ")
    val keyPattern = AI_SCOPE_KEYS.joinToString("|") { Regex.escape(it) }
    val regex = Regex("(?i)\\b($keyPattern)\\s*=\\s*")
    val matches = regex.findAll(cleaned).toList()
    if (matches.isEmpty()) return emptyMap()

    return matches.mapIndexed { index, match ->
        val key = normalizeAiScopeKey(match.groupValues[1])
        val valueStart = match.range.last + 1
        val valueEnd = if (index + 1 < matches.size) {
            matches[index + 1].range.first
        } else {
            cleaned.length
        }
        val value = cleaned.substring(valueStart, valueEnd)
            .trim()
            .removePrefix("-")
            .removePrefix("*")
            .trim()
        key to value
    }.toMap()
}

private val AI_SCOPE_KEYS = listOf(
    "can_id",
    "can id",
    "can-id",
    "can",
    "match_bytes",
    "match bytes",
    "match-bytes",
    "match",
    "value_offset",
    "value offset",
    "value-offset",
    "offset",
    "value_length",
    "value length",
    "value-length",
    "length",
    "len",
    "signed",
    "endian",
    "byte_order",
    "byte order",
    "byte-order",
    "scale",
    "add",
    "offset_add",
    "offset add",
    "offset-add",
    "confidence",
    "label",
)

private fun parseAiMatchBytes(text: String?): List<String>? {
    val tokens = text?.trim()?.split(Regex("\\s+"))?.filter { it.isNotBlank() } ?: return null
    if (tokens.size != 8) return null

    return tokens.map { token ->
        if (token == "--") {
            ""
        } else {
            val value = token.removePrefix("0x").removePrefix("0X").toIntOrNull(16)
                ?: return null
            if (value !in 0..0xFF) return null
            value.toString(16).uppercase().padStart(2, '0')
        }
    }
}

private fun parseCanId(text: String): Int? {
    val normalized = text.trim()
        .removePrefix("0x")
        .removePrefix("0X")
        .replace(" ", "")
    if (normalized.isBlank()) return null
    return normalized.toIntOrNull(16)?.takeIf { it in 0..0x1FFFFFFF }
}

private fun formatMatchBytes(matchBytes: List<String>): String =
    matchBytes.map { value -> value.ifBlank { "--" } }.joinToString(" ")

private fun compactDouble(value: Double): String {
    val asLong = value.toLong()
    return if (value == asLong.toDouble()) asLong.toString() else value.toString()
}
