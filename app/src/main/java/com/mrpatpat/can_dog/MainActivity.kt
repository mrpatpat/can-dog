package com.mrpatpat.can_dog

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrpatpat.can_dog.ui.theme.CandogTheme
import kotlin.math.max

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CandogTheme {
                CanDogApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CanDogApp() {
    val context = LocalContext.current
    val controller = remember { CanSnifferController(context) }

    DisposableEffect(controller) {
        onDispose { controller.dispose() }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            TopAppBar(
                title = {
                    Text("can-dog")
                },
            )
        },
    ) { innerPadding ->
        SnifferScreen(
            controller = controller,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        )
    }
}

@Composable
fun SnifferScreen(
    controller: CanSnifferController,
    modifier: Modifier = Modifier,
) {
    var viewMode by remember { mutableStateOf(FrameViewMode.Raw) }
    var listFilterText by remember { mutableStateOf("") }
    var scopeIdText by remember { mutableStateOf("") }
    var scopeMatchBytes by remember { mutableStateOf(List(8) { "" }) }
    var scopeValueOffsetText by remember { mutableStateOf("0") }
    var scopeValueLengthText by remember { mutableStateOf("8") }
    var scopeSigned by remember { mutableStateOf(false) }
    var scopeLittleEndian by remember { mutableStateOf(false) }
    var scopeScaleText by remember { mutableStateOf("1") }
    var scopeValueOffsetAddText by remember { mutableStateOf("0") }
    var scopeAiIdeaText by remember { mutableStateOf("") }
    var scopeAiStatusText by remember { mutableStateOf("") }
    val selectedFilter = CanIdFilter.fromText(listFilterText)
    val filteredFrames = selectedFilter?.let { filter ->
        controller.frames.filter(filter::matches)
    } ?: controller.frames
    val filteredAggregates = selectedFilter?.let { filter ->
        controller.aggregateFrames.filter { filter.matches(it.latestFrame) }
    } ?: controller.aggregateFrames

    Column(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatusPanel(controller)
        CanIdFilterField(
            value = listFilterText,
            onValueChange = { listFilterText = it },
            label = "List CAN ID filter",
            placeholder = "empty = all, e.g. 621",
        )
        ViewModePicker(viewMode, onModeSelected = { viewMode = it })
        when (viewMode) {
            FrameViewMode.Raw -> FrameList(filteredFrames, Modifier.weight(1f))
            FrameViewMode.Aggregated -> AggregateFrameList(
                rows = filteredAggregates,
                modifier = Modifier.weight(1f),
            )
            FrameViewMode.Scope -> ScopeView(
                frames = controller.frames,
                aggregateFrames = controller.aggregateFrames,
                selectedBitrateLabel = controller.selectedBitrate.label,
                listFilterText = listFilterText,
                onEmailScope = controller::shareScopeSettingsByEmail,
                scopeIdText = scopeIdText,
                onScopeIdTextChange = { scopeIdText = it },
                matchBytes = scopeMatchBytes,
                onMatchByteChange = { index, value ->
                    scopeMatchBytes = scopeMatchBytes.toMutableList().also {
                        it[index] = value
                    }
                },
                valueOffsetText = scopeValueOffsetText,
                onValueOffsetTextChange = { scopeValueOffsetText = it },
                valueLengthText = scopeValueLengthText,
                onValueLengthTextChange = { scopeValueLengthText = it },
                signed = scopeSigned,
                onSignedChange = { scopeSigned = it },
                littleEndian = scopeLittleEndian,
                onLittleEndianChange = { scopeLittleEndian = it },
                scaleText = scopeScaleText,
                onScaleTextChange = { scopeScaleText = it },
                valueOffsetAddText = scopeValueOffsetAddText,
                onValueOffsetAddTextChange = { scopeValueOffsetAddText = it },
                aiIdeaText = scopeAiIdeaText,
                onAiIdeaTextChange = { scopeAiIdeaText = it },
                aiStatusText = scopeAiStatusText,
                onAiStatusTextChange = { scopeAiStatusText = it },
                onApplyAiSuggestion = { suggestion ->
                    scopeIdText = suggestion.canIdText
                    scopeMatchBytes = suggestion.matchBytes
                    scopeValueOffsetText = suggestion.valueOffsetText
                    scopeValueLengthText = suggestion.valueLengthText
                    scopeSigned = suggestion.signed
                    scopeLittleEndian = suggestion.littleEndian
                    scopeScaleText = suggestion.scaleText
                    scopeValueOffsetAddText = suggestion.addText
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private data class CanIdFilter(
    val id: Int,
    val isExtended: Boolean,
    val isRemote: Boolean,
) {
    fun matches(frame: CanFrame): Boolean =
        id < 0 ||
        frame.id == id &&
            frame.isExtended == isExtended &&
            frame.isRemote == isRemote

    companion object {
        fun fromTextOrAll(text: String): CanIdFilter =
            fromText(text) ?: CanIdFilter(id = -1, isExtended = false, isRemote = false)

        fun fromText(text: String): CanIdFilter? {
            val trimmed = text.trim()
            if (trimmed.isEmpty()) return null

            val normalized = trimmed
                .removePrefix("0x")
                .removePrefix("0X")
                .replace(" ", "")
            val id = normalized.toIntOrNull(16) ?: return null
            if (id !in 0..0x1FFFFFFF) return null

            return CanIdFilter(
                id = id,
                isExtended = id > 0x7FF,
                isRemote = false,
            )
        }
    }
}

private enum class FrameViewMode(val label: String) {
    Raw("Raw"),
    Aggregated("By ID"),
    Scope("Scope"),
}

@Composable
private fun ViewModePicker(
    selected: FrameViewMode,
    onModeSelected: (FrameViewMode) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        FrameViewMode.entries.forEachIndexed { index, mode ->
            SegmentedButton(
                selected = selected == mode,
                onClick = { onModeSelected(mode) },
                shape = SegmentedButtonDefaults.itemShape(index, FrameViewMode.entries.size),
            ) {
                Text(mode.label)
            }
        }
    }
}

@Composable
private fun CanIdFilterField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ScopeView(
    frames: List<CanFrame>,
    aggregateFrames: List<AggregateCanFrame>,
    selectedBitrateLabel: String,
    listFilterText: String,
    onEmailScope: (String) -> Unit,
    scopeIdText: String,
    onScopeIdTextChange: (String) -> Unit,
    matchBytes: List<String>,
    onMatchByteChange: (Int, String) -> Unit,
    valueOffsetText: String,
    onValueOffsetTextChange: (String) -> Unit,
    valueLengthText: String,
    onValueLengthTextChange: (String) -> Unit,
    signed: Boolean,
    onSignedChange: (Boolean) -> Unit,
    littleEndian: Boolean,
    onLittleEndianChange: (Boolean) -> Unit,
    scaleText: String,
    onScaleTextChange: (String) -> Unit,
    valueOffsetAddText: String,
    onValueOffsetAddTextChange: (String) -> Unit,
    aiIdeaText: String,
    onAiIdeaTextChange: (String) -> Unit,
    aiStatusText: String,
    onAiStatusTextChange: (String) -> Unit,
    onApplyAiSuggestion: (AiScopeSuggestion) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val currentAiScopeSettings = AiScopeSettings(
        canIdText = scopeIdText,
        matchBytes = matchBytes,
        valueOffsetText = valueOffsetText,
        valueLengthText = valueLengthText,
        signed = signed,
        littleEndian = littleEndian,
        scaleText = scaleText,
        addText = valueOffsetAddText,
    )
    val config = ScopeConfig.from(
        filter = CanIdFilter.fromTextOrAll(scopeIdText),
        matchBytes = matchBytes,
        valueOffsetText = valueOffsetText,
        valueLengthText = valueLengthText,
        signed = signed,
        littleEndian = littleEndian,
        scaleText = scaleText,
        valueOffsetAddText = valueOffsetAddText,
    )
    val samples = config?.let { scope ->
        frames.asSequence()
            .filter(scope.filter::matches)
            .mapNotNull(scope::decode)
            .toList()
            .takeLast(300)
    } ?: emptyList()
    val latest = samples.lastOrNull()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CanIdFilterField(
            value = scopeIdText,
            onValueChange = onScopeIdTextChange,
            label = "Scope CAN ID",
            placeholder = "e.g. 621",
        )
        ScopeMatchBytes(
            values = matchBytes,
            onValueChange = onMatchByteChange,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = valueOffsetText,
                onValueChange = onValueOffsetTextChange,
                label = { Text("Offset") },
                singleLine = true,
                modifier = Modifier.weight(0.75f),
            )
            OutlinedTextField(
                value = valueLengthText,
                onValueChange = onValueLengthTextChange,
                label = { Text("Len") },
                singleLine = true,
                modifier = Modifier.weight(0.65f),
            )
            ToggleButton(
                text = if (signed) "Signed" else "Unsigned",
                onClick = { onSignedChange(!signed) },
                modifier = Modifier.weight(1.1f),
            )
            ToggleButton(
                text = if (littleEndian) "Little endian" else "Big endian",
                onClick = { onLittleEndianChange(!littleEndian) },
                modifier = Modifier.weight(1.2f),
            )
            OutlinedTextField(
                value = scaleText,
                onValueChange = onScaleTextChange,
                label = { Text("Scale") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = valueOffsetAddText,
                onValueChange = onValueOffsetAddTextChange,
                label = { Text("Add") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }
        OutlinedTextField(
            value = aiIdeaText,
            onValueChange = onAiIdeaTextChange,
            label = { Text("AI idea") },
            placeholder = { Text("e.g. suspect RPM, pedal pressed, expected 2000-5000") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val prompt = buildAiScopePrompt(
                        userIdea = aiIdeaText,
                        listFilterText = listFilterText,
                        selectedBitrateLabel = selectedBitrateLabel,
                        currentScope = currentAiScopeSettings,
                        aggregateFrames = aggregateFrames,
                        frames = frames,
                    )
                    clipboard.setPrimaryClip(ClipData.newPlainText("can-dog AI prompt", prompt))
                    onAiStatusTextChange("AI prompt copied")
                },
                modifier = Modifier.weight(1f),
            ) {
                Text("Copy AI prompt")
            }
            OutlinedButton(
                onClick = {
                    val clipText = clipboard.primaryClip
                        ?.takeIf { it.itemCount > 0 }
                        ?.getItemAt(0)
                        ?.coerceToText(context)
                        ?.toString()
                        .orEmpty()
                    val result = parseAiScopeSuggestion(clipText)
                    val suggestion = result.suggestion
                    if (suggestion == null) {
                        onAiStatusTextChange(result.error ?: "Invalid AI result")
                    } else {
                        onApplyAiSuggestion(suggestion)
                        val confidence = suggestion.confidence?.let { " (${(it * 100).toInt()}%)" }.orEmpty()
                        onAiStatusTextChange("Applied ${suggestion.label ?: "AI scope"}$confidence")
                    }
                },
                modifier = Modifier.weight(1f),
            ) {
                Text("Apply AI result")
            }
        }
        if (aiStatusText.isNotBlank()) {
            Text(
                text = aiStatusText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(
            onClick = {
                val text = buildScopeEmailText(
                    scopeIdText = scopeIdText,
                    matchBytes = matchBytes,
                    valueOffsetText = valueOffsetText,
                    valueLengthText = valueLengthText,
                    signed = signed,
                    littleEndian = littleEndian,
                    scaleText = scaleText,
                    valueOffsetAddText = valueOffsetAddText,
                    latest = latest,
                )
                onEmailScope(text)
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Email scope")
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = latest?.formattedValue ?: "No scope samples",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = scopeStatusText(config, samples.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = latest?.rawText ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                ScopeGraph(
                    samples = samples,
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun ToggleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
    ) {
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ScopeMatchBytes(
    values: List<String>,
    onValueChange: (Int, String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Match bytes",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            values.forEachIndexed { index, value ->
                OutlinedTextField(
                    value = value,
                    onValueChange = { onValueChange(index, it.take(2)) },
                    label = { Text(index.toString()) },
                    placeholder = { Text("--") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ScopeGraph(
    samples: List<ScopeSample>,
    modifier: Modifier = Modifier,
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.width
            val height = size.height
            if (width <= 0f || height <= 0f) return@Canvas

            repeat(4) { index ->
                val y = height * index / 3f
                drawLine(gridColor, Offset(0f, y), Offset(width, y), strokeWidth = 1f)
            }

            if (samples.size < 2) return@Canvas

            val minValue = samples.minOf { it.value }
            val maxValue = samples.maxOf { it.value }
            val range = max(0.000001, maxValue - minValue)
            val step = width / (samples.size - 1)
            var previous: Offset? = null

            samples.forEachIndexed { index, sample ->
                val x = index * step
                val y = height - (((sample.value - minValue) / range).toFloat() * height)
                val point = Offset(x, y.coerceIn(0f, height))
                previous?.let {
                    drawLine(lineColor, it, point, strokeWidth = 3f)
                }
                previous = point
            }
        }
        if (samples.isNotEmpty()) {
            val minValue = samples.minOf { it.value }
            val maxValue = samples.maxOf { it.value }
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp),
            ) {
                Text(
                    text = "%.2f".format(maxValue),
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "%.2f".format(minValue),
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor,
                )
            }
        }
    }
}

@Composable
private fun StatusPanel(controller: CanSnifferController) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = controller.statusText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Classic CAN, SLCAN, ${controller.selectedBitrate.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = "${controller.frames.size} frames",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            if (!controller.isConnected) {
                BitratePicker(controller)
                DevicePicker(controller)
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!controller.isConnected) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = controller::refreshDevices,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Refresh")
                        }
                        Button(
                            onClick = controller::connect,
                            enabled = controller.selectedDevice?.isSerial == true,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Connect")
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = controller::disconnect,
                        enabled = controller.isConnected,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Disconnect")
                    }
                    OutlinedButton(
                        onClick = controller::clearFrames,
                        enabled = controller.frames.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Clear")
                    }
                    OutlinedButton(
                        onClick = controller::shareLogByEmail,
                        enabled = controller.logFrameCount > 0,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Email log")
                    }
                }
            }
        }
    }
}

@Composable
private fun BitratePicker(controller: CanSnifferController) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "CAN bitrate",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CanBitrate.entries.chunked(3).forEach { group ->
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    group.forEach { bitrate ->
                        OutlinedButton(
                            onClick = { controller.selectBitrate(bitrate) },
                            enabled = !controller.isConnected,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = if (controller.selectedBitrate == bitrate) {
                                    "* ${bitrate.label}"
                                } else {
                                    bitrate.label
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DevicePicker(controller: CanSnifferController) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (controller.devices.isEmpty()) {
            Text(
                text = "No USB devices detected. Check the OTG adapter and Android USB host support.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return
        }

        controller.devices.forEach { device ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(
                        selected = controller.selectedDevice == device,
                        enabled = !controller.isConnected,
                        onClick = { controller.selectDevice(device) },
                    )
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = controller.selectedDevice == device,
                    enabled = !controller.isConnected,
                    onClick = { controller.selectDevice(device) },
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = device.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = device.usbIdText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun FrameList(
    frames: List<CanFrame>,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HeaderCell("Time", Modifier.weight(1.1f))
            HeaderCell("ID", Modifier.weight(1.1f))
            HeaderCell("DLC", Modifier.weight(0.5f))
            HeaderCell("Data", Modifier.weight(2.3f))
        }
        HorizontalDivider()

        if (frames.isEmpty()) {
            Spacer(Modifier.height(48.dp))
            Text(
                text = "No CAN frames received yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            return
        }

        val firstTimestamp = frames.first().timestampMillis
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            reverseLayout = true,
        ) {
            items(frames.asReversed()) { frame ->
                FrameRow(frame, firstTimestamp)
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun AggregateFrameList(
    rows: List<AggregateCanFrame>,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HeaderCell("ID", Modifier.weight(1.0f))
            HeaderCell("Count", Modifier.weight(0.8f))
            HeaderCell("ms", Modifier.weight(0.8f))
            HeaderCell("DLC", Modifier.weight(0.5f))
            HeaderCell("Data", Modifier.weight(2.2f))
        }
        HorizontalDivider()

        if (rows.isEmpty()) {
            Spacer(Modifier.height(48.dp))
            Text(
                text = "No CAN IDs received yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            return
        }

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(rows) { row ->
                AggregateFrameRow(row)
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun HeaderCell(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun FrameRow(frame: CanFrame, firstTimestamp: Long) {
    val timeText = "%8.3f".format((frame.timestampMillis - firstTimestamp) / 1000.0)
    val idSuffix = when {
        frame.isRemote && frame.isExtended -> " XR"
        frame.isRemote -> " R"
        frame.isExtended -> " X"
        else -> ""
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MonoText(timeText, Modifier.weight(1.1f))
        MonoText(frame.idText + idSuffix, Modifier.weight(1.1f))
        MonoText(frame.dlc.toString(), Modifier.weight(0.5f))
        MonoText(frame.dataText.ifEmpty { "-" }, Modifier.weight(2.3f))
    }
}

@Composable
private fun AggregateFrameRow(row: AggregateCanFrame) {
    val frame = row.latestFrame
    val idSuffix = when {
        frame.isRemote && frame.isExtended -> " XR"
        frame.isRemote -> " R"
        frame.isExtended -> " X"
        else -> ""
    }
    val periodText = row.periodMillis?.toString() ?: "-"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MonoText(frame.idText + idSuffix, Modifier.weight(1.0f))
        MonoText(row.count.toString(), Modifier.weight(0.8f))
        MonoText(periodText, Modifier.weight(0.8f))
        MonoText(frame.dlc.toString(), Modifier.weight(0.5f))
        MonoText(frame.dataText.ifEmpty { "-" }, Modifier.weight(2.2f))
    }
}

private data class ScopeConfig(
    val filter: CanIdFilter,
    val matchBytes: List<Int?>,
    val valueOffset: Int,
    val valueLength: Int,
    val signed: Boolean,
    val littleEndian: Boolean,
    val scale: Double,
    val valueOffsetAdd: Double,
) {
    fun decode(frame: CanFrame): ScopeSample? {
        if (frame.isRemote) return null
        for (index in matchBytes.indices) {
            val expected = matchBytes[index] ?: continue
            if (index >= frame.data.size) return null
            if ((frame.data[index].toInt() and 0xFF) != expected) return null
        }
        if (valueOffset < 0 || valueLength !in 1..8) return null
        if (valueOffset + valueLength > frame.data.size) return null

        val raw = decodeInteger(
            bytes = frame.data,
            offset = valueOffset,
            length = valueLength,
            signed = signed,
            littleEndian = littleEndian,
        )
        val value = raw * scale + valueOffsetAdd

        return ScopeSample(
            timestampMillis = frame.timestampMillis,
            rawValue = raw,
            value = value,
            formattedValue = "%.2f".format(value),
            rawText = raw.toLong().toString(),
        )
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as ScopeConfig

        if (filter != other.filter) return false
        if (matchBytes != other.matchBytes) return false
        if (valueOffset != other.valueOffset) return false
        if (valueLength != other.valueLength) return false
        if (signed != other.signed) return false
        if (littleEndian != other.littleEndian) return false
        if (scale != other.scale) return false
        if (valueOffsetAdd != other.valueOffsetAdd) return false

        return true
    }

    override fun hashCode(): Int {
        var result = filter.hashCode()
        result = 31 * result + matchBytes.hashCode()
        result = 31 * result + valueOffset
        result = 31 * result + valueLength
        result = 31 * result + signed.hashCode()
        result = 31 * result + littleEndian.hashCode()
        result = 31 * result + scale.hashCode()
        result = 31 * result + valueOffsetAdd.hashCode()
        return result
    }

    companion object {
        fun from(
            filter: CanIdFilter?,
            matchBytes: List<String>,
            valueOffsetText: String,
            valueLengthText: String,
            signed: Boolean,
            littleEndian: Boolean,
            scaleText: String,
            valueOffsetAddText: String,
        ): ScopeConfig? {
            val selectedFilter = filter ?: return null
            val parsedMatchBytes = parseMatchBytes(matchBytes) ?: return null
            val valueOffset = valueOffsetText.trim().toIntOrNull() ?: return null
            val valueLength = valueLengthText.trim().toIntOrNull() ?: return null
            val scale = scaleText.trim().toDoubleOrNull() ?: return null
            val valueOffsetAdd = valueOffsetAddText.trim().toDoubleOrNull() ?: return null

            if (valueOffset !in 0..7 || valueLength !in 1..8) return null

            return ScopeConfig(
                filter = selectedFilter,
                matchBytes = parsedMatchBytes,
                valueOffset = valueOffset,
                valueLength = valueLength,
                signed = signed,
                littleEndian = littleEndian,
                scale = scale,
                valueOffsetAdd = valueOffsetAdd,
            )
        }
    }
}

private data class ScopeSample(
    val timestampMillis: Long,
    val rawValue: Double,
    val value: Double,
    val formattedValue: String,
    val rawText: String,
)

private fun scopeStatusText(config: ScopeConfig?, sampleCount: Int): String =
    when {
        config == null -> "Select an ID and valid decode settings"
        sampleCount == 0 && config.filter.id < 0 -> "Waiting for any matching frames"
        sampleCount == 0 -> "Waiting for frames matching ${config.filter.id.toString(16).uppercase()}"
        else -> "$sampleCount samples, bytes ${config.valueOffset}..${config.valueOffset + config.valueLength - 1}"
    }

private fun buildScopeEmailText(
    scopeIdText: String,
    matchBytes: List<String>,
    valueOffsetText: String,
    valueLengthText: String,
    signed: Boolean,
    littleEndian: Boolean,
    scaleText: String,
    valueOffsetAddText: String,
    latest: ScopeSample?,
): String = buildString {
    appendLine("can-dog scope settings")
    appendLine()
    appendLine("CAN ID: ${scopeIdText.ifBlank { "-" }}")
    appendLine(
        "Match bytes: " + matchBytes.mapIndexed { index, value ->
            "b$index=${value.ifBlank { "--" }}"
        }.joinToString(" "),
    )
    appendLine("Value offset: ${valueOffsetText.ifBlank { "-" }}")
    appendLine("Value length: ${valueLengthText.ifBlank { "-" }}")
    appendLine("Format: ${if (signed) "signed" else "unsigned"}, ${if (littleEndian) "little endian" else "big endian"}")
    appendLine("Scale: ${scaleText.ifBlank { "-" }}")
    appendLine("Add: ${valueOffsetAddText.ifBlank { "-" }}")
    appendLine("Latest decoded: ${latest?.formattedValue ?: "-"}")
    appendLine("Latest raw: ${latest?.rawText ?: "-"}")
}

private fun parseMatchBytes(values: List<String>): List<Int?>? {
    if (values.size != 8) return null

    return values.map { text ->
        val trimmed = text
            .trim()
            .removePrefix("0x")
            .removePrefix("0X")
        if (trimmed.isEmpty()) {
            null
        } else {
            trimmed.toIntOrNull(16)?.takeIf { it in 0..0xFF } ?: return null
        }
    }
}

private fun decodeInteger(
    bytes: ByteArray,
    offset: Int,
    length: Int,
    signed: Boolean,
    littleEndian: Boolean,
): Double {
    var value = 0L
    for (index in 0 until length) {
        val byteIndex = if (littleEndian) offset + index else offset + length - 1 - index
        value = value or ((bytes[byteIndex].toLong() and 0xFFL) shl (index * 8))
    }

    if (signed && length < 8) {
        val signBit = 1L shl (length * 8 - 1)
        if ((value and signBit) != 0L) {
            value -= 1L shl (length * 8)
        }
    }

    return value.toDouble()
}

@Composable
private fun MonoText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.bodyMedium,
        fontFamily = FontFamily.Monospace,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
