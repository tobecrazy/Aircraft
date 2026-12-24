package com.young.developtools.gui

import com.young.foundation.R as FoundationR

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import com.young.developtools.R
import com.young.developtools.viewmodel.BatteryState
import com.young.developtools.viewmodel.CoreUsage
import com.young.developtools.viewmodel.CpuState
import com.young.developtools.viewmodel.DeviceInfoUiState
import com.young.developtools.viewmodel.DeviceInfoViewModel
import com.young.developtools.viewmodel.DiskState
import com.young.developtools.viewmodel.MemoryState
import com.young.developtools.viewmodel.NetworkState
import com.young.developtools.viewmodel.NetworkType
import com.young.developtools.viewmodel.TimeState
import com.young.developtools.viewmodel.formatBytes
import kotlinx.coroutines.launch
import com.young.developtools.ui.theme.BackgroundDark
import com.young.developtools.ui.theme.HeaderBackground
import com.young.developtools.ui.theme.AccentGreen
import com.young.developtools.ui.theme.DividerGreen
import com.young.developtools.ui.theme.TextBright
import com.young.developtools.ui.theme.TextBody
import com.young.developtools.ui.theme.TextSubtle
import com.young.developtools.ui.theme.TextMuted
import com.young.developtools.ui.theme.AircraftTheme

class DeviceInfoActivity : BaseAircraftActivity() {

    private lateinit var viewModel: DeviceInfoViewModel

    // True while a foldable's hinge reports FLAT (device unfolded) — widens the Current time and System Info rows.
    private val systemInfoWide = mutableStateOf(false)

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val pct = if (scale > 0) (level * 100 / scale) else 0
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                    || status == BatteryManager.BATTERY_STATUS_FULL
            viewModel.updateBattery(pct, charging)
        }
    }

    override fun initializeViewModel(savedInstanceState: Bundle?) {
        viewModel = ViewModelProvider(this, DeviceInfoViewModel.Factory(this))[DeviceInfoViewModel::class.java]
        // Static identity is initialized once here; dynamic sampling starts and
        // stops with screen visibility in onStart/onStop.
        viewModel.initStaticInfo()
    }

    override fun initializeUI() {
        supportActionBar?.hide()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            AircraftTheme {
                val uiState by viewModel.uiState.collectAsState()
                DeviceInfoScreen(
                    uiState = uiState,
                    systemInfoWide = systemInfoWide.value,
                    onBack = { finish() }
                )
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                WindowInfoTracker.getOrCreate(this@DeviceInfoActivity)
                    .windowLayoutInfo(this@DeviceInfoActivity)
                    .collect { layoutInfo ->
                        val foldFeature = layoutInfo.displayFeatures
                            .filterIsInstance<FoldingFeature>()
                            .firstOrNull()
                        systemInfoWide.value =
                            foldFeature != null && foldFeature.state == FoldingFeature.State.FLAT
                    }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Battery receiver and periodic sampling both follow STARTED visibility.
        // System-only broadcast; declaring NOT_EXPORTED keeps ordinary apps out.
        ContextCompat.registerReceiver(
            this,
            batteryReceiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        viewModel.startSampling()
    }

    override fun onStop() {
        super.onStop()
        viewModel.stopSampling()
        runCatching { unregisterReceiver(batteryReceiver) }
    }
}

// ── Tactical palette (matches peer screens) ──────────────────────────────

private val TextPrimary = Color.White
private val Red = Color(0xFFFF4444)
private val Yellow = Color(0xFFFFFF00)

// Font scale at which side-by-side rows no longer fit their text and stack.
private const val LARGE_TEXT_FONT_SCALE = 1.3f

private fun pctColor(pct: Int): Color = when {
    pct >= 80 -> Red
    pct >= 50 -> Yellow
    else -> Color(0xFF00FF88)
}

private fun batteryPctColor(pct: Int): Color = when {
    pct <= 15 -> Red
    pct <= 30 -> Yellow
    else -> TextPrimary
}

// ── Screen ───────────────────────────────────────────────────────────────

@Composable
fun DeviceInfoScreen(
    uiState: DeviceInfoUiState,
    systemInfoWide: Boolean,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .safeDrawingPadding()
    ) {
        MonitorHeader(onBack = onBack)
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(DividerGreen))

        // Adaptive (skill Step 4): foldable-unfolded state OR a genuinely wide window
        // both trigger the two-column hero/system rows. The OR keeps the existing
        // systemInfoWide contract (and its tests) intact on narrow windows.
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val wide = systemInfoWide || maxWidth >= 600.dp
            // Enlarged text needs the extra width, so the two resource cards
            // stack even when the window itself is wide enough.
            val statsStacked =
                maxWidth < 480.dp || LocalDensity.current.fontScale >= LARGE_TEXT_FONT_SCALE
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .testTag("device_info_scroll")
                    .padding(horizontal = 14.dp)
            ) {
                HeroCard(uiState.staticInfo, uiState.time, wide = wide)
                SectionHeader(FoundationR.string.device_info_section_resources)
                CpuCard(cpu = uiState.cpu, cpuInfo = uiState.staticInfo.cpuInfo)
                MemoryDiskRow(uiState.memory, uiState.disk, stacked = statsStacked)
                BatteryCard(uiState.battery)
                NetworkCard(uiState.network)
                SectionHeader(FoundationR.string.device_info_section_system)
                SystemInfoCard(uiState.staticInfo, systemInfoWide = wide)
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun MonitorHeader(onBack: () -> Unit) {
    // Height is a minimum so a 200% font scale grows the bar instead of
    // clipping the title; the title also wraps rather than being cut off.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .background(HeaderBackground)
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 4.dp)
                .size(48.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_header_back),
                contentDescription = stringResource(FoundationR.string.history_cancel),
                tint = AccentGreen
            )
        }
        Text(
            text = stringResource(FoundationR.string.title_activity_device_info),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 56.dp, vertical = 8.dp),
            color = AccentGreen,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.25.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SectionHeader(titleRes: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 22.dp)
            .semantics { heading() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(14.dp)
                .background(AccentGreen)
        )
        Text(
            text = stringResource(titleRes),
            modifier = Modifier.padding(start = 8.dp),
            color = Color(0x88FFFFFF),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.2.sp
        )
    }
}

@Composable
private fun HeroCard(
    staticInfo: com.young.developtools.viewmodel.DeviceStaticInfo,
    time: TimeState,
    wide: Boolean
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
            .background(
                Brush.linearGradient(listOf(Color(0x2E152033), Color(0x1E162B28))),
                shape
            )
            .border(1.dp, Color(0x3300FF88), shape)
            .padding(horizontal = 18.dp, vertical = 18.dp)
    ) {
        GaugeChip(
            text = stringResource(FoundationR.string.device_info_title),
            textColor = TextBright,
            textSize = 11.sp
        )
        Text(
            text = staticInfo.deviceModel,
            modifier = Modifier.padding(top = 14.dp),
            color = TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        // Chips wrap to a second line at font scales where two no longer fit.
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GaugeChip(
                text = staticInfo.androidVersion,
                textColor = AccentGreen,
                textSize = 11.sp,
            )
            GaugeChip(
                text = staticInfo.appVersion,
                textColor = TextBright,
                textSize = 11.sp
            )
        }
        Text(
            text = stringResource(FoundationR.string.device_info_summary),
            modifier = Modifier.padding(top = 10.dp),
            color = TextBody,
            fontSize = 13.sp,
            fontFamily = FontFamily.Monospace,
            lineHeight = 20.sp
        )
        if (wide) {
            // Foldable unfolded: current time + uptime share one row.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HeroTimeItem(FoundationR.string.device_info_current_time, time.currentTime, AccentGreen, Modifier.weight(1f))
                HeroTimeItem(FoundationR.string.device_info_uptime, time.uptime, TextPrimary, Modifier.weight(1f))
            }
        } else {
            HeroTimeItem(
                FoundationR.string.device_info_current_time, time.currentTime, AccentGreen,
                Modifier.fillMaxWidth().padding(top = 16.dp)
            )
            HeroTimeItem(
                FoundationR.string.device_info_uptime, time.uptime, TextPrimary,
                Modifier.fillMaxWidth().padding(top = 10.dp)
            )
        }
    }
}

@Composable
private fun HeroTimeItem(labelRes: Int, value: String, valueColor: Color, modifier: Modifier) {
    InfoItem(
        labelRes = labelRes,
        value = value,
        valueColor = valueColor,
        valueSize = 14.sp,
        valueBold = true,
        modifier = modifier
    )
}

@Composable
private fun CpuCard(cpu: CpuState, cpuInfo: String) {
    // At a large font scale the reading column would squeeze the cpu info to
    // zero width, so the reading stacks below the heading instead.
    val stacked = LocalDensity.current.fontScale >= LARGE_TEXT_FONT_SCALE
    CardBox(modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Column {
            if (stacked) {
                CpuHeading(cpuInfo = cpuInfo)
                CpuReading(
                    cpu = cpu,
                    stacked = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                )
            } else {
                Row {
                    CpuHeading(cpuInfo = cpuInfo, modifier = Modifier.weight(1f))
                    CpuReading(
                        cpu = cpu,
                        stacked = false,
                        modifier = Modifier.padding(start = 12.dp)
                    )
                }
            }
            PercentBar(pct = cpu.overallPct, modifier = Modifier.padding(top = 12.dp))
            Column(
                modifier = Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                cpu.coreUsages.forEach { core ->
                    CoreUsageRow(core, cpuIsEstimate = cpu.isEstimate)
                }
            }
        }
    }
}

@Composable
private fun CpuHeading(cpuInfo: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = stringResource(FoundationR.string.device_info_cpu),
            color = TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        Text(
            text = cpuInfo,
            modifier = Modifier.padding(top = 6.dp),
            color = TextSubtle,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun CpuReading(cpu: CpuState, stacked: Boolean, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = if (stacked) Alignment.Start else Alignment.End
    ) {
        Text(
            text = cpuOverallPctText(cpu),
            color = AccentGreen,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        // Wrapping chips keep the estimate marker on screen when the text
        // doubles in size.
        FlowRow(
            modifier = Modifier
                .padding(top = 4.dp)
                .let { if (stacked) it.fillMaxWidth() else it },
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            GaugeChip(
                text = cpuTempText(cpu.temperature),
                textColor = if (cpu.temperature == null) Color(0x88FFFFFF) else TextPrimary,
                textSize = 10.sp,
                bold = false
            )
            // Estimate marker pairs with the ~% number so the fallback value
            // is never presented as measured.
            if (cpu.isEstimate) {
                GaugeChip(
                    text = stringResource(FoundationR.string.device_info_cpu_estimated),
                    textColor = Color(0x99FFFFFF),
                    textSize = 10.sp,
                    bold = false
                )
            }
        }
    }
}

@Composable
private fun CoreUsageRow(core: CoreUsage, cpuIsEstimate: Boolean) {
    val shape = RoundedCornerShape(8.dp)
    val container = Modifier
        .fillMaxWidth()
        .background(Color(0x1A252A3A), shape)
        .border(1.dp, Color(0x33FFFFFF), shape)
        .padding(horizontal = 12.dp, vertical = 8.dp)
    // A long value at a large font scale would consume the weighted bar, so
    // the bar moves to a full-width line below the label and value.
    if (LocalDensity.current.fontScale >= LARGE_TEXT_FONT_SCALE) {
        Column(modifier = container) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CoreIndexLabel(core)
                Text(
                    text = corePctText(core, cpuIsEstimate),
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp),
                    color = AccentGreen,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.End
                )
            }
            PercentBar(
                pct = if (core.isOnline && core.pctAvailable) core.pct else 0,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                barHeight = 4.dp
            )
        }
        return
    }
    Row(
        modifier = container,
        verticalAlignment = Alignment.CenterVertically
    ) {
        CoreIndexLabel(core)
        PercentBar(
            pct = if (core.isOnline && core.pctAvailable) core.pct else 0,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp),
            barHeight = 4.dp
        )
        Text(
            text = corePctText(core, cpuIsEstimate),
            color = AccentGreen,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun CoreIndexLabel(core: CoreUsage) {
    Text(
        text = String.format(LocalLocale.current.platformLocale, "C%02d", core.index),
        color = TextMuted,
        fontSize = 9.sp,
        fontFamily = FontFamily.Monospace
    )
}

@Composable
private fun corePctText(core: CoreUsage, cpuIsEstimate: Boolean): String = when {
    !core.isOnline -> stringResource(FoundationR.string.device_info_cpu_core_off)
    !core.pctAvailable -> stringResource(FoundationR.string.device_info_cpu_unavailable)
    cpuIsEstimate && core.freqMhz != null ->
        stringResource(FoundationR.string.device_info_fmt_core_pct_freq_est, core.pct, core.freqMhz)
    core.freqMhz != null -> stringResource(FoundationR.string.device_info_fmt_core_pct_freq, core.pct, core.freqMhz)
    else -> stringResource(FoundationR.string.device_info_fmt_core_pct, core.pct)
}

@Composable
private fun cpuOverallPctText(cpu: CpuState): String = when {
    !cpu.overallPctAvailable -> stringResource(FoundationR.string.device_info_cpu_unavailable)
    cpu.isEstimate -> stringResource(FoundationR.string.device_info_fmt_pct_est, cpu.overallPct)
    else -> stringResource(FoundationR.string.device_info_fmt_pct, cpu.overallPct)
}

@Composable
private fun cpuTempText(temp: Float?): String =
    if (temp != null) {
        stringResource(FoundationR.string.device_info_fmt_cpu_temp, temp)
    } else {
        stringResource(FoundationR.string.device_info_cpu_temp_na)
    }

@Composable
private fun MemoryDiskRow(memory: MemoryState, disk: DiskState, stacked: Boolean = false) {
    // Narrow phones stack the two stat cards vertically so neither is squeezed;
    // wider windows keep the side-by-side row.
    if (stacked) {
        Column(modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
            ResourceStatCard(
                labelRes = FoundationR.string.device_info_memory,
                scopeRes = FoundationR.string.device_info_memory_scope,
                available = memory.pctAvailable,
                pct = memory.pct,
                detail = stringResource(
                    FoundationR.string.device_info_fmt_memory_detail,
                    memory.usedGB, memory.availGB, memory.totalGB,
                    memory.buffersGB, memory.cachedGB
                ),
                modifier = Modifier.fillMaxWidth()
            )
            ResourceStatCard(
                labelRes = FoundationR.string.device_info_disk,
                scopeRes = FoundationR.string.device_info_disk_scope,
                available = disk.pctAvailable,
                pct = disk.pct,
                detail = stringResource(
                    FoundationR.string.device_info_fmt_disk_detail,
                    disk.usedGB, disk.availGB, disk.totalGB
                ),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
            )
        }
        return
    }
    Row(modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        ResourceStatCard(
            labelRes = FoundationR.string.device_info_memory,
            scopeRes = FoundationR.string.device_info_memory_scope,
            available = memory.pctAvailable,
            pct = memory.pct,
            detail = stringResource(
                FoundationR.string.device_info_fmt_memory_detail,
                memory.usedGB, memory.availGB, memory.totalGB,
                memory.buffersGB, memory.cachedGB
            ),
            modifier = Modifier.weight(1f).padding(end = 5.dp)
        )
        ResourceStatCard(
            labelRes = FoundationR.string.device_info_disk,
            scopeRes = FoundationR.string.device_info_disk_scope,
            available = disk.pctAvailable,
            pct = disk.pct,
            detail = stringResource(
                FoundationR.string.device_info_fmt_disk_detail,
                disk.usedGB, disk.availGB, disk.totalGB
            ),
            modifier = Modifier.weight(1f).padding(start = 5.dp)
        )
    }
}

@Composable
private fun ResourceStatCard(
    labelRes: Int,
    scopeRes: Int,
    available: Boolean,
    pct: Int,
    detail: String,
    modifier: Modifier = Modifier
) {
    // An unreadable source must not look like a measured 0%; render N/A and
    // keep the empty track uncolored.
    val unavailableText = stringResource(FoundationR.string.device_info_cpu_unavailable)
    CardBox(modifier = modifier) {
        Column {
            ItemLabel(labelRes)
            Text(
                text = stringResource(scopeRes),
                color = TextMuted,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = if (available) stringResource(FoundationR.string.device_info_fmt_pct, pct) else unavailableText,
                modifier = Modifier.padding(top = 8.dp),
                color = if (available) pctColor(pct) else TextMuted,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            PercentBar(pct = if (available) pct else 0, modifier = Modifier.padding(top = 10.dp))
            Text(
                text = if (available) detail else unavailableText,
                modifier = Modifier.padding(top = 10.dp),
                color = TextSubtle,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun BatteryCard(battery: BatteryState) {
    CardBox(modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Column {
            ItemLabel(FoundationR.string.device_info_battery)
            Row(
                modifier = Modifier.padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(FoundationR.string.device_info_fmt_pct, battery.pct),
                    color = batteryPctColor(battery.pct),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.width(10.dp))
                GaugeChip(
                    text = stringResource(
                        if (battery.isCharging) FoundationR.string.device_info_battery_charging
                        else FoundationR.string.device_info_battery_discharging
                    ),
                    textColor = TextBright,
                    textSize = 10.sp,
                    bold = false
                )
            }
        }
    }
}

@Composable
private fun NetworkCard(network: NetworkState) {
    CardBox(modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Column {
            ItemLabel(FoundationR.string.device_info_network)
            Text(
                text = networkName(network.type),
                modifier = Modifier.padding(top = 8.dp),
                color = if (network.type == NetworkType.OFFLINE) Red else TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = network.detail,
                modifier = Modifier.padding(top = 4.dp),
                color = TextBody,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
            if (network.type != NetworkType.OFFLINE) {
                Text(
                    text = if (network.throughputReady) {
                        stringResource(
                            FoundationR.string.device_info_net_throughput,
                            formatBytes(network.rxBytesPerSec),
                            formatBytes(network.txBytesPerSec)
                        )
                    } else {
                        stringResource(FoundationR.string.device_info_net_throughput_init)
                    },
                    modifier = Modifier.padding(top = 8.dp),
                    color = AccentGreen,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = stringResource(FoundationR.string.device_info_net_ip, network.ipAddress),
                    modifier = Modifier.padding(top = 4.dp),
                    color = TextMuted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun networkName(type: NetworkType): String = stringResource(
    when (type) {
        NetworkType.OFFLINE -> FoundationR.string.device_info_net_offline
        NetworkType.WIFI -> FoundationR.string.device_info_net_wifi
        NetworkType.CELLULAR -> FoundationR.string.device_info_net_cellular
        NetworkType.ETHERNET -> FoundationR.string.device_info_net_ethernet
        NetworkType.OTHER -> FoundationR.string.device_info_net_online
    }
)

@Composable
private fun SystemInfoCard(
    staticInfo: com.young.developtools.viewmodel.DeviceStaticInfo,
    systemInfoWide: Boolean
) {
    CardBox(modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        if (systemInfoWide) {
            // Foldable unfolded: screen info + boot time share one row.
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                InfoItem(
                    labelRes = FoundationR.string.device_info_screen_resolution,
                    value = staticInfo.screenResolution,
                    valueColor = TextBody,
                    valueSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                InfoItem(
                    labelRes = FoundationR.string.device_info_boot_time,
                    value = staticInfo.bootTime,
                    valueColor = TextBody,
                    valueSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            Column {
                InfoItem(
                    labelRes = FoundationR.string.device_info_screen_resolution,
                    value = staticInfo.screenResolution,
                    valueColor = TextBody,
                    valueSize = 12.sp,
                    modifier = Modifier.fillMaxWidth()
                )
                InfoItem(
                    labelRes = FoundationR.string.device_info_boot_time,
                    value = staticInfo.bootTime,
                    valueColor = TextBody,
                    valueSize = 12.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 4.dp)
                )
            }
        }
    }
}

// ── Shared pieces ────────────────────────────────────────────────────────

@Composable
private fun CardBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .background(Color(0x20252A3A), shape)
            .border(1.dp, Color(0x2200FF88), shape)
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        content()
    }
}

@Composable
private fun ItemBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .background(Color(0x1A252A3A), shape)
            .border(1.dp, Color(0x33FFFFFF), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        content()
    }
}

@Composable
private fun ItemLabel(labelRes: Int) {
    Text(
        text = stringResource(labelRes),
        color = TextMuted,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace
    )
}

@Composable
private fun InfoItem(
    labelRes: Int,
    value: String,
    valueColor: Color,
    valueSize: androidx.compose.ui.unit.TextUnit,
    valueBold: Boolean = false,
    modifier: Modifier = Modifier
) {
    ItemBox(modifier = modifier) {
        Column {
            ItemLabel(labelRes)
            Text(
                text = value,
                modifier = Modifier.padding(top = 6.dp),
                color = valueColor,
                fontSize = valueSize,
                fontWeight = if (valueBold) FontWeight.Bold else FontWeight.Normal,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun GaugeChip(
    text: String,
    textColor: Color,
    textSize: androidx.compose.ui.unit.TextUnit,
    bold: Boolean = true
) {
    Text(
        text = text,
        modifier = Modifier
            .background(Color(0x18FFFFFF), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        color = textColor,
        fontSize = textSize,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        fontFamily = FontFamily.Monospace,
        maxLines = 3,
        softWrap = true
    )
}

@Composable
private fun PercentBar(pct: Int, modifier: Modifier = Modifier, barHeight: Dp = 6.dp) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight)
            .background(Color(0x1AFFFFFF), shape)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth((pct.coerceIn(0, 100)) / 100f)
                .background(pctColor(pct), shape)
        )
    }
}

// ── Preview ──────────────────────────────────────────────────────────────

private fun previewUiState(): DeviceInfoUiState = DeviceInfoUiState(
    staticInfo = com.young.developtools.viewmodel.DeviceStaticInfo(
        deviceModel = "GOOGLE PIXEL 9",
        androidVersion = "Android 15 (API 35)",
        cpuInfo = "Tensor G4 | 8 cores | arm64-v8a",
        screenResolution = "1080 x 2340 @ 420dpi",
        bootTime = "2026-08-22 08:30:00",
        appVersion = "v1.2.9"
    ),
    cpu = CpuState(
        overallPct = 34,
        overallPctAvailable = true,
        coreUsages = List(8) { i ->
            CoreUsage(index = i, pct = (i * 11) % 100, freqMhz = 1800 + i * 100, pctAvailable = true)
        },
        temperature = 45.7f
    ),
    memory = MemoryState(pct = 61, usedGB = 5.2, availGB = 3.1, totalGB = 8.0, buffersGB = 0.31, cachedGB = 1.2, pctAvailable = true),
    disk = DiskState(pct = 47, usedGB = 48.1, availGB = 54.0, totalGB = 102.4, pctAvailable = true),
    network = NetworkState(
        type = NetworkType.WIFI,
        detail = "HOME_5G 300Mbps RSSI:-52dBm [4/4]",
        rxBytesPerSec = 245760,
        txBytesPerSec = 40960,
        ipAddress = "192.168.1.23",
        throughputReady = true
    ),
    battery = BatteryState(pct = 76, isCharging = false),
    time = TimeState(
        currentTime = "2026-08-22 08:39:47",
        uptime = "1 day 02:03:04"
    )
)

@Preview(showBackground = true, widthDp = 420, heightDp = 960)
@Composable
private fun DeviceInfoScreenPreview() {
    AircraftTheme {
        DeviceInfoScreen(uiState = previewUiState(), systemInfoWide = false, onBack = {})
    }
}

@Preview(showBackground = true, widthDp = 800, heightDp = 840)
@Composable
private fun DeviceInfoScreenUnfoldedPreview() {
    AircraftTheme {
        DeviceInfoScreen(uiState = previewUiState(), systemInfoWide = true, onBack = {})
    }
}
