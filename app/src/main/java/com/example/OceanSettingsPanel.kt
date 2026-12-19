package com.example

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private val PanelGlassBg = Color(0xD605101E)
private val SectionGlassBg = Color(0x0EFFFFFF)
private val PanelBorder = Color(0x3DA8DEF8)
private val SectionBorder = Color(0x22A8DEF8)
private val AccentCyan = Color(0xFF4ECBE0)
private val TextPrimary = Color(0xFFEFF7FD)
private val TextSecondary = Color(0xCCC4E0F2)
private val InputBg = Color(0xB8020A14)
private val WakeActiveGreen = Color(0xFF4DE09D)
private val GuideGreen = Color(0xFF2EFA6B)

@Composable
fun OceanSettingsPanel(
  params: OceanParams,
  activePresetKey: String,
  historyEntries: List<OceanHistoryEntry>,
  selectedHistoryId: String?,
  idleProgress: Float,
  isFullscreen: Boolean,
  onParamsChange: (OceanParams) -> Unit,
  onApplyPreset: (OceanPreset) -> Unit,
  onApplyHistory: (OceanHistoryEntry, Int) -> Unit,
  onOverwriteHistory: (String) -> Unit,
  onDeleteHistory: (String) -> Unit,
  onSave: () -> Unit,
  onReset: () -> Unit,
  onCopyJson: () -> Unit,
  onResetShipPosition: () -> Unit,
  onToggleFullscreen: () -> Unit,
  onClose: () -> Unit,
  onUserInteract: () -> Unit,
  modifier: Modifier = Modifier
) {
  val scrollState = rememberScrollState()
  val scope = rememberCoroutineScope()
  val focusManager = LocalFocusManager.current

  var ySea by remember { mutableIntStateOf(0) }
  var yWaves by remember { mutableIntStateOf(0) }
  var yVWake by remember { mutableIntStateOf(0) }
  var yProp by remember { mutableIntStateOf(0) }
  var yBow by remember { mutableIntStateOf(0) }
  var ySide by remember { mutableIntStateOf(0) }
  var yLight by remember { mutableIntStateOf(0) }
  var yOptics by remember { mutableIntStateOf(0) }
  var yShip by remember { mutableIntStateOf(0) }
  var opticsExpanded by remember { mutableStateOf(false) }

  Surface(
    shape = RoundedCornerShape(22.dp),
    color = PanelGlassBg,
    border = BorderStroke(1.dp, PanelBorder),
    shadowElevation = 20.dp,
    modifier = modifier
      .widthIn(max = 430.dp)
      .fillMaxWidth()
      .pointerInput(Unit) {
        awaitPointerEventScope {
          while (true) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            event.changes.forEach { it.consume() }
          }
        }
      }
      .testTag("control_panel")
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      // Header
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
          Text(
            text = "海面・航跡ディスプレイ設定",
            color = TextPrimary,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Bold
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Box(
              modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(WakeActiveGreen)
            )
            Text(text = "スリープ防止: 有効", color = TextSecondary, fontSize = 10.5.sp)
            Text(
              text = OceanPrefs.APP_VERSION,
              color = AccentCyan.copy(alpha = 0.85f),
              fontSize = 9.5.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0x1F4ECBE0))
                .border(0.5.dp, Color(0x404ECBE0), RoundedCornerShape(4.dp))
                .padding(horizontal = 4.dp, vertical = 1.dp)
                .testTag("app_version_badge")
            )
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = {
              onUserInteract()
              onToggleFullscreen()
            },
            modifier = Modifier.testTag("fullscreen_button")
          ) {
            Icon(
              imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
              contentDescription = if (isFullscreen) "全画面を解除" else "全画面にする",
              tint = TextPrimary
            )
          }
          IconButton(
            onClick = onClose,
            modifier = Modifier.testTag("close_panel_button")
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "パネルを閉じる",
              tint = TextPrimary
            )
          }
        }
      }

      // 5s auto-hide bar
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(2.dp)
          .background(Color(0x14FFFFFF))
      ) {
        Box(
          modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(idleProgress.coerceIn(0f, 1f))
            .background(Brush.horizontalGradient(listOf(Color(0x664ECBE0), AccentCyan)))
        )
      }

      // Presets row
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        OCEAN_PRESETS.forEach { preset ->
          val active = preset.key == activePresetKey
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(999.dp))
              .background(if (active) Color(0x3D4ECBE0) else Color(0x10FFFFFF))
              .border(
                1.dp,
                if (active) AccentCyan else Color(0x30A8DEF8),
                RoundedCornerShape(999.dp)
              )
              .clickable(role = Role.Button) {
                onUserInteract()
                onApplyPreset(preset)
              }
              .padding(horizontal = 11.dp, vertical = 6.dp)
              .testTag("preset_${preset.key}")
          ) {
            Text(
              text = preset.label,
              color = TextPrimary,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1
            )
          }
        }
      }

      // Quick jump nav pills
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        val navItems = listOf(
          "海面&光" to ySea,
          "波・泡" to yWaves,
          "V字" to yVWake,
          "水流" to yProp,
          "船首" to yBow,
          "側面" to ySide,
          "光" to yLight,
          "光学" to yOptics,
          "船" to yShip
        )
        navItems.forEach { (label, targetY) ->
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(8.dp))
              .background(Color(0x0DFFFFFF))
              .border(1.dp, Color(0x26A8DEF8), RoundedCornerShape(8.dp))
              .clickable(role = Role.Button) {
                onUserInteract()
                scope.launch { scrollState.animateScrollTo(targetY) }
              }
              .padding(horizontal = 9.dp, vertical = 5.dp)
          ) {
            Text(text = label, color = TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
          }
        }
      }

      // Scrollable sections
      Column(
        modifier = Modifier
          .weight(1f, fill = false)
          .verticalScroll(scrollState)
          .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
      ) {
        // Sea & Guide
        SectionCard("海面＆光", "水深・カラー", Modifier.onGloballyPositioned { ySea = it.positionInParent().y.roundToInt() }) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Box(
                modifier = Modifier
                  .size(12.dp)
                  .clip(RoundedCornerShape(3.dp))
                  .border(2.dp, GuideGreen, RoundedCornerShape(3.dp))
              )
              Text(text = "船体ガイド表示（緑線）", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Switch(
              checked = params.guideEnabled,
              onCheckedChange = {
                onUserInteract()
                onParamsChange(params.copy(guideEnabled = it))
              },
              colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color(0xFF22C55E)
              ),
              modifier = Modifier.testTag("switch_guide")
            )
          }
          HorizontalDivider(color = Color(0x18A8DEF8), modifier = Modifier.padding(bottom = 6.dp))
          DualRow("スケール（カメラ距離）", params.scale, 4f..42f, 1, testTag = "scale") { onUserInteract(); onParamsChange(params.copy(scale = it)) }
          DualRow("水深", params.waterDepth, 0.2f..12f, 1, "m", "water_depth") { onUserInteract(); onParamsChange(params.copy(waterDepth = it)) }

          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            HexColorChip("浅瀬", params.shallowColor, Modifier.weight(1f), "shallow") { onUserInteract(); onParamsChange(params.copy(shallowColor = it)) }
            HexColorChip("深海", params.deepColor, Modifier.weight(1f), "deep") { onUserInteract(); onParamsChange(params.copy(deepColor = it)) }
            HexColorChip("海底", params.seabedColor, Modifier.weight(1f), "seabed") { onUserInteract(); onParamsChange(params.copy(seabedColor = it)) }
          }
        }

        // Waves & Global Noise
        SectionCard("海面波・全体ノイズ", formatFlowFromHeading(params.shipHeading), Modifier.onGloballyPositioned { yWaves = it.positionInParent().y.roundToInt() }) {
          DualRow("大波の高さ", params.bigWaveHeight, 0f..2.5f, 2, testTag = "big_wave") { onUserInteract(); onParamsChange(params.copy(bigWaveHeight = it)) }
          DualRow("波の細かさ", params.waveFine, 0.3f..2.5f, 2, testTag = "wave_fine") { onUserInteract(); onParamsChange(params.copy(waveFine = it)) }
          DualRow("流速倍率（全体）", params.currentSpeed, 0f..2.5f, 2, "x", "current_speed") { onUserInteract(); onParamsChange(params.copy(currentSpeed = it)) }
          DualRow("小波のノイズ量(起伏)", params.rippleNoise, 0f..2.5f, 2, testTag = "ripple_noise") { onUserInteract(); onParamsChange(params.copy(rippleNoise = it)) }
          DualRow("海面全体の浮遊泡", params.floatingFoam, 0f..2f, 2, testTag = "floating_foam") { onUserInteract(); onParamsChange(params.copy(floatingFoam = it)) }
        }

        // 1. V-Wake
        SectionCard("1. V字航跡（ハの字波）", "Kelvin Arms", Modifier.onGloballyPositioned { yVWake = it.positionInParent().y.roundToInt() }) {
          DualRow("展開角度", params.vAngle, 5f..45f, 1, "°", "v_angle") { onUserInteract(); onParamsChange(params.copy(vAngle = it)) }
          DualRow("最大幅（飽和）", params.vMaxWidth, 0.05f..0.90f, 2, testTag = "v_max_width") { onUserInteract(); onParamsChange(params.copy(vMaxWidth = it)) }
          DualRow("飽和距離", params.vSatDist, 0.10f..1.50f, 2, testTag = "v_sat_dist") { onUserInteract(); onParamsChange(params.copy(vSatDist = it)) }
          DualRow("V字波の太さ", params.vThickness, 0.008f..0.14f, 3, testTag = "v_thickness") { onUserInteract(); onParamsChange(params.copy(vThickness = it)) }
          DualRow("減衰距離", params.vDecay, 0.15f..3f, 2, testTag = "v_decay") { onUserInteract(); onParamsChange(params.copy(vDecay = it)) }
          DualRow("ノイズ", params.vNoise, 0f..1f, 2, testTag = "v_noise") { onUserInteract(); onParamsChange(params.copy(vNoise = it)) }
          DualRow("濃さ", params.vIntensity, 0f..2f, 2, testTag = "v_intensity") { onUserInteract(); onParamsChange(params.copy(vIntensity = it)) }
        }

        // 2. Center Prop Wash
        SectionCard("2. 中央スクリュー流", "Prop Wash", Modifier.onGloballyPositioned { yProp = it.positionInParent().y.roundToInt() }) {
          DualRow("流速幅", params.propWidth, 0.006f..0.14f, 3, testTag = "prop_width") { onUserInteract(); onParamsChange(params.copy(propWidth = it)) }
          DualRow("水流の濃さ", params.propIntensity, 0f..2f, 2, testTag = "prop_intensity") { onUserInteract(); onParamsChange(params.copy(propIntensity = it)) }
          DualRow("水流ノイズ(乱れ)", params.propNoise, 0f..1f, 2, testTag = "prop_noise") { onUserInteract(); onParamsChange(params.copy(propNoise = it)) }
          DualRow("減衰距離", params.propDecay, 0.10f..3f, 2, testTag = "prop_decay") { onUserInteract(); onParamsChange(params.copy(propDecay = it)) }
        }

        // 3. Bow Spray
        SectionCard("3. 船首のしぶき", "Bow Spray", Modifier.onGloballyPositioned { yBow = it.positionInParent().y.roundToInt() }) {
          DualRow("しぶきの幅", params.bowWidth, 0.010f..0.14f, 3, testTag = "bow_width") { onUserInteract(); onParamsChange(params.copy(bowWidth = it)) }
          DualRow("しぶきノイズ", params.bowNoise, 0f..1f, 2, testTag = "bow_noise") { onUserInteract(); onParamsChange(params.copy(bowNoise = it)) }
          DualRow("しぶきの濃さ", params.bowIntensity, 0f..2f, 2, testTag = "bow_intensity") { onUserInteract(); onParamsChange(params.copy(bowIntensity = it)) }
        }

        // 4. Hull Side Foam
        SectionCard("4. 船体側面の泡", "Side Foam", Modifier.onGloballyPositioned { ySide = it.positionInParent().y.roundToInt() }) {
          DualRow("側面の泡幅", params.sideWidth, 0.004f..0.06f, 3, testTag = "side_width") { onUserInteract(); onParamsChange(params.copy(sideWidth = it)) }
          DualRow("泡ノイズ", params.sideNoise, 0f..1f, 2, testTag = "side_noise") { onUserInteract(); onParamsChange(params.copy(sideNoise = it)) }
          DualRow("側面の泡の濃さ", params.sideIntensity, 0f..2f, 2, testTag = "side_intensity") { onUserInteract(); onParamsChange(params.copy(sideIntensity = it)) }
        }

        // Light Settings
        SectionCard("光の設定", "Sun & Glint", Modifier.onGloballyPositioned { yLight = it.positionInParent().y.roundToInt() }) {
          HexColorChip("太陽光の色", params.sunColor, Modifier.fillMaxWidth().padding(bottom = 6.dp), "sun") { onUserInteract(); onParamsChange(params.copy(sunColor = it)) }
          DualRow("方位角", params.sunAzimuth, 0f..360f, 0, "°", "sun_azimuth") { onUserInteract(); onParamsChange(params.copy(sunAzimuth = it)) }
          DualRow("仰角", params.sunElevation, 5f..85f, 0, "°", "sun_elevation") { onUserInteract(); onParamsChange(params.copy(sunElevation = it)) }
        }

        // Collapsible Advanced Optics & Wave Layers
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = SectionGlassBg,
          border = BorderStroke(1.dp, SectionBorder),
          modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { yOptics = it.positionInParent().y.roundToInt() }
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button) {
                  onUserInteract()
                  opticsExpanded = !opticsExpanded
                }
                .padding(vertical = 4.dp)
                .testTag("toggle_optics_section"),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(text = "追加光学・波レイヤー", color = AccentCyan, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
              Text(
                text = if (opticsExpanded) "格納 ▴" else "展開 ▾",
                color = TextSecondary,
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace
              )
            }
            if (opticsExpanded) {
              HorizontalDivider(color = Color(0x18A8DEF8), modifier = Modifier.padding(vertical = 5.dp))
              DualRow("SSS強度（波頭透過光）", params.sssIntensity, 0f..2.5f, 2, testTag = "sss_intensity") { onUserInteract(); onParamsChange(params.copy(sssIntensity = it)) }
              DualRow("スペキュラー強さ", params.specStrength, 0f..2.5f, 2, testTag = "spec_strength") { onUserInteract(); onParamsChange(params.copy(specStrength = it)) }
              DualRow("スペキュラー鋭さ", params.specSharpness, 0.3f..2.5f, 2, testTag = "spec_sharpness") { onUserInteract(); onParamsChange(params.copy(specSharpness = it)) }
              DualRow("フレネル反射率", params.fresnelAmount, 0f..2f, 2, testTag = "fresnel_amount") { onUserInteract(); onParamsChange(params.copy(fresnelAmount = it)) }
              DualRow("谷間AO（影の深さ）", params.troughAO, 0f..2f, 2, testTag = "trough_ao") { onUserInteract(); onParamsChange(params.copy(troughAO = it)) }
              DualRow("マイクロさざ波量", params.capillaryAmount, 0f..2.5f, 2, testTag = "capillary_amount") { onUserInteract(); onParamsChange(params.copy(capillaryAmount = it)) }
              DualRow("マクロ色ムラ量", params.macroVarAmount, 0f..2f, 2, testTag = "macro_var_amount") { onUserInteract(); onParamsChange(params.copy(macroVarAmount = it)) }
              DualRow("露光量（明るさ）", params.exposure, 0.4f..2.2f, 2, testTag = "exposure") { onUserInteract(); onParamsChange(params.copy(exposure = it)) }
            }
          }
        }

        // Ship / Plastic Model Settings
        SectionCard("船・プラモデル設定", formatHeading(params.shipHeading), Modifier.onGloballyPositioned { yShip = it.positionInParent().y.roundToInt() }) {
          DualRow("船の長さ", params.shipLength, 0.10f..1.20f, 2, testTag = "ship_length") { onUserInteract(); onParamsChange(params.copy(shipLength = it)) }
          DualRow("船の幅", params.shipWidth, 0.02f..0.30f, 3, testTag = "ship_width") { onUserInteract(); onParamsChange(params.copy(shipWidth = it)) }
          DualRow("船の向き(角度)", params.shipHeading, -180f..180f, 0, "°", "ship_heading") { onUserInteract(); onParamsChange(params.copy(shipHeading = it)) }
          DualRow("船速", params.shipSpeed, 0f..3f, 2, testTag = "ship_speed") { onUserInteract(); onParamsChange(params.copy(shipSpeed = it)) }
          HorizontalDivider(color = Color(0x18A8DEF8), modifier = Modifier.padding(top = 6.dp, bottom = 6.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(text = "船の位置（画面ドラッグで移動）", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
              Text(
                text = "X: ${String.format(Locale.US, "%.2f", params.shipOffsetX)} / Y: ${String.format(Locale.US, "%.2f", params.shipOffsetY)}",
                color = TextSecondary,
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace
              )
            }
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .height(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0x14FFFFFF))
                .border(1.dp, Color(0x38A8DEF8), RoundedCornerShape(8.dp))
                .clickable(role = Role.Button) {
                  onUserInteract()
                  onResetShipPosition()
                }
                .padding(horizontal = 10.dp)
                .testTag("btn_reset_ship_pos")
            ) {
              Text(text = "中央に戻す", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
          }
        }
      }

      // Saved history strip (recent 5 FIFO snapshots)
      HorizontalDivider(color = Color(0x22A8DEF8))
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .background(Color(0x40020A16))
          .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = "保存履歴（直近${historyEntries.size}/${OceanPrefs.MAX_HISTORY}件）",
            color = TextSecondary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold
          )
          if (selectedHistoryId != null && historyEntries.any { it.id == selectedHistoryId }) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0x264ECBE0))
                .border(1.dp, Color(0x884ECBE0), RoundedCornerShape(6.dp))
                .clickable(role = Role.Button) {
                  onUserInteract()
                  focusManager.clearFocus()
                  onOverwriteHistory(selectedHistoryId)
                }
                .padding(horizontal = 8.dp, vertical = 3.dp)
                .testTag("btn_history_overwrite")
            ) {
              Text(text = "選択中を上書き", color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
          }
        }
        if (historyEntries.isEmpty()) {
          Text(
            text = "「保存」を押すと現在の全設定を最大5件まで記録します",
            color = Color(0x88C4E0F2),
            fontSize = 10.sp,
            modifier = Modifier.padding(vertical = 2.dp)
          )
        } else {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            historyEntries.forEachIndexed { idx, entry ->
              val selected = entry.id == selectedHistoryId
              val swatchRgb = remember(entry.params.shallowColor) {
                OceanPrefs.hexToFloatTriple(entry.params.shallowColor)
              }
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                  .minimumInteractiveComponentSize()
                  .clip(RoundedCornerShape(10.dp))
                  .background(if (selected) Color(0x364ECBE0) else Color(0x14FFFFFF))
                  .border(
                    1.dp,
                    if (selected) AccentCyan else Color(0x2FA8DEF8),
                    RoundedCornerShape(10.dp)
                  )
                  .clickable(role = Role.Button) {
                    onUserInteract()
                    focusManager.clearFocus()
                    onApplyHistory(entry, idx + 1)
                  }
                  .padding(start = 8.dp, end = 2.dp)
                  .testTag("history_slot_${idx + 1}")
              ) {
                Text(
                  text = "${idx + 1}",
                  color = if (selected) AccentCyan else TextSecondary,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                  fontFamily = FontFamily.Monospace
                )
                Spacer(Modifier.width(5.dp))
                Box(
                  modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Color(swatchRgb[0], swatchRgb[1], swatchRgb[2]))
                    .border(0.5.dp, Color(0x88FFFFFF), CircleShape)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                  text = entry.shortLabel(),
                  color = TextPrimary,
                  fontSize = 10.sp,
                  fontFamily = FontFamily.Monospace,
                  maxLines = 1
                )
                IconButton(
                  onClick = {
                    onUserInteract()
                    onDeleteHistory(entry.id)
                  },
                  modifier = Modifier.testTag("history_delete_${idx + 1}")
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "履歴${idx + 1}を削除",
                    tint = TextSecondary,
                    modifier = Modifier.size(14.dp)
                  )
                }
              }
            }
          }
        }
      }

      // Footer actions: Save / Reset / JSON copy
      HorizontalDivider(color = Color(0x18A8DEF8))
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(Color(0x59020A16))
          .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        FooterActionBtn("保存", true, Modifier.weight(1f), "btn_save") {
          onUserInteract()
          focusManager.clearFocus()
          onSave()
        }
        FooterActionBtn("初期値", false, Modifier.weight(1f), "btn_reset") {
          onUserInteract()
          focusManager.clearFocus()
          onReset()
        }
        FooterActionBtn("JSONコピー", false, Modifier.weight(1.1f), "btn_json") {
          onUserInteract()
          onCopyJson()
        }
      }
    }
  }
}

@Composable
private fun FooterActionBtn(
  label: String,
  primary: Boolean,
  modifier: Modifier,
  testTag: String,
  onClick: () -> Unit
) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .minimumInteractiveComponentSize()
      .height(36.dp)
      .clip(RoundedCornerShape(10.dp))
      .background(if (primary) Color(0x3D4ECBE0) else Color(0x14FFFFFF))
      .border(1.dp, if (primary) Color(0x9E4ECBE0) else Color(0x38A8DEF8), RoundedCornerShape(10.dp))
      .clickable(role = Role.Button, onClick = onClick)
      .padding(horizontal = 6.dp)
      .testTag(testTag)
  ) {
    Text(text = label, color = TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
  }
}

@Composable
private fun SectionCard(
  title: String,
  badge: String,
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = SectionGlassBg,
    border = BorderStroke(1.dp, SectionBorder),
    modifier = modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(text = title, color = AccentCyan, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        Text(text = badge, color = TextSecondary, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
      }
      content()
    }
  }
}

@Composable
private fun HexColorChip(
  label: String,
  hex: String,
  modifier: Modifier,
  testTag: String,
  onHexChange: (String) -> Unit
) {
  val focusManager = LocalFocusManager.current
  var isFocused by remember { mutableStateOf(false) }
  var text by remember { mutableStateOf(hex.uppercase(Locale.US)) }
  LaunchedEffect(hex, isFocused) { if (!isFocused) text = hex.uppercase(Locale.US) }
  val swatchColor = remember(hex) {
    val rgb = OceanPrefs.hexToFloatTriple(hex)
    Color(rgb[0], rgb[1], rgb[2])
  }

  Column(
    modifier = modifier
      .clip(RoundedCornerShape(9.dp))
      .background(Color(0x40000000))
      .border(1.dp, Color(0x24A8DEF8), RoundedCornerShape(9.dp))
      .padding(6.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp)
  ) {
    Text(text = label, color = TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
      Box(
        modifier = Modifier
          .size(22.dp)
          .clip(RoundedCornerShape(5.dp))
          .background(swatchColor)
          .border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(5.dp))
      )
      BasicTextField(
        value = text,
        onValueChange = { raw ->
          val cleaned = raw.uppercase(Locale.US).take(7)
          text = cleaned
          val candidate = cleaned.removePrefix("#")
          if (candidate.length == 6 && candidate.all { it.isDigit() || it in 'A'..'F' }) {
            onHexChange("#$candidate")
          }
        },
        singleLine = true,
        textStyle = TextStyle(
          color = TextPrimary,
          fontFamily = FontFamily.Monospace,
          fontSize = 10.5.sp,
          textAlign = TextAlign.Center
        ),
        cursorBrush = SolidColor(AccentCyan),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        modifier = Modifier
          .weight(1f)
          .height(24.dp)
          .clip(RoundedCornerShape(5.dp))
          .background(InputBg)
          .border(1.dp, if (isFocused) AccentCyan else Color(0x33A8DEF8), RoundedCornerShape(5.dp))
          .padding(horizontal = 4.dp, vertical = 4.dp)
          .onFocusChanged { isFocused = it.isFocused; if (!it.isFocused) text = hex.uppercase(Locale.US) }
          .testTag("hex_$testTag")
      )
    }
  }
}

@Composable
private fun DualRow(
  label: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  decimals: Int,
  unit: String = "",
  testTag: String,
  onValueChange: (Float) -> Unit
) {
  val focusManager = LocalFocusManager.current
  var isFocused by remember { mutableStateOf(false) }
  var textVal by remember { mutableStateOf(formatNum(value, decimals)) }
  val allowNegative = range.start < 0f

  LaunchedEffect(value, isFocused) {
    if (!isFocused) textVal = formatNum(value, decimals)
  }

  Column(modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
    Text(text = label, color = TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Slider(
        value = value.coerceIn(range.start, range.endInclusive),
        onValueChange = { raw ->
          if (isFocused) {
            isFocused = false
            focusManager.clearFocus()
          }
          val clamped = raw.coerceIn(range.start, range.endInclusive)
          val snapped = if (decimals == 0) clamped.roundToInt().toFloat() else clamped
          textVal = formatNum(snapped, decimals)
          onValueChange(snapped)
        },
        valueRange = range,
        colors = SliderDefaults.colors(
          thumbColor = Color(0xFFF2FBFF),
          activeTrackColor = AccentCyan,
          inactiveTrackColor = Color(0x29FFFFFF)
        ),
        modifier = Modifier.weight(1f).height(44.dp).testTag("slider_$testTag")
      )
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
          .width(74.dp)
          .height(30.dp)
          .clip(RoundedCornerShape(7.dp))
          .background(InputBg)
          .border(1.dp, if (isFocused) AccentCyan else Color(0x3DB2E0F8), RoundedCornerShape(7.dp))
          .padding(horizontal = 6.dp)
      ) {
        BasicTextField(
          value = textVal,
          onValueChange = { raw ->
            val sb = StringBuilder()
            var hasDot = false
            raw.forEachIndexed { idx, ch ->
              when {
                ch == '-' && allowNegative && idx == 0 && sb.isEmpty() -> sb.append(ch)
                ch.isDigit() -> sb.append(ch)
                ch == '.' && decimals > 0 && !hasDot -> {
                  hasDot = true
                  sb.append(ch)
                }
              }
            }
            val filtered = sb.toString()
            textVal = filtered
            if (filtered.isNotEmpty() && filtered != "-" && filtered != "." && filtered != "-.") {
              filtered.toFloatOrNull()?.let { parsed ->
                onValueChange(parsed.coerceIn(range.start, range.endInclusive))
              }
            }
          },
          singleLine = true,
          textStyle = TextStyle(
            color = TextPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End
          ),
          cursorBrush = SolidColor(AccentCyan),
          keyboardOptions = KeyboardOptions(
            keyboardType = when {
              allowNegative -> KeyboardType.Text
              decimals == 0 -> KeyboardType.Number
              else -> KeyboardType.Decimal
            },
            imeAction = ImeAction.Done
          ),
          keyboardActions = KeyboardActions(onDone = {
            textVal.toFloatOrNull()?.let { onValueChange(it.coerceIn(range.start, range.endInclusive)) }
            focusManager.clearFocus()
          }),
          modifier = Modifier
            .weight(1f)
            .onFocusChanged { isFocused = it.isFocused; if (!it.isFocused) textVal = formatNum(value, decimals) }
            .testTag("input_$testTag")
        )
        if (unit.isNotEmpty()) {
          Text(text = unit, color = TextSecondary, fontSize = 10.sp, modifier = Modifier.padding(start = 2.dp))
        }
      }
    }
  }
}

private fun formatNum(value: Float, decimals: Int): String =
  if (decimals == 0) value.roundToInt().toString()
  else String.format(Locale.US, "%.${decimals}f", value)

private fun formatHeading(deg: Float): String {
  val d = deg.roundToInt().coerceIn(-180, 180)
  val dirs = arrayOf("←", "↖", "↑", "↗", "→", "↘", "↓", "↙")
  val idx = (((d.toFloat() / 45f).roundToInt() % 8) + 8) % 8
  val prefix = if (d > 0) "+" else ""
  return "$prefix$d° (${dirs[idx]})"
}

private fun formatFlowFromHeading(headingDeg: Float): String {
  var flow = (((headingDeg.roundToInt() + 180) + 180) % 360 + 360) % 360 - 180
  if (flow == -180) flow = 180
  return "流れ: ${formatHeading(flow.toFloat())}"
}
