package com.example

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class OceanParams(
  val guideEnabled: Boolean = false,
  val scale: Float = 24.0f,
  val waterDepth: Float = 9.5f,
  val shallowColor: String = "#36586B",
  val deepColor: String = "#0C1824",
  val seabedColor: String = "#1A2730",
  val bigWaveHeight: Float = 0.05f,
  val waveFine: Float = 1.55f,
  val currentSpeed: Float = 0.40f,
  val rippleNoise: Float = 0.35f,
  val floatingFoam: Float = 0.25f,
  val vAngle: Float = 27.0f,
  val vMaxWidth: Float = 0.30f,
  val vSatDist: Float = 0.52f,
  val vThickness: Float = 0.052f,
  val vDecay: Float = 1.75f,
  val vNoise: Float = 0.38f,
  val vIntensity: Float = 1.35f,
  val propWidth: Float = 0.040f,
  val propIntensity: Float = 0.75f,
  val propNoise: Float = 0.44f,
  val propDecay: Float = 0.80f,
  val bowWidth: Float = 0.052f,
  val bowNoise: Float = 0.72f,
  val bowIntensity: Float = 1.15f,
  val sideWidth: Float = 0.020f,
  val sideNoise: Float = 0.78f,
  val sideIntensity: Float = 0.92f,
  val sunAzimuth: Float = 345f,
  val sunElevation: Float = 23f,
  val sunColor: String = "#D8E6F5",
  val shipLength: Float = 0.71f,
  val shipWidth: Float = 0.090f,
  val shipHeading: Float = 0f,
  val shipSpeed: Float = 1.45f,
  val shipOffsetX: Float = -0.26744775f,
  val shipOffsetY: Float = -0.01630839f,
  val sssIntensity: Float = 0.45f,
  val specStrength: Float = 0.25f,
  val specSharpness: Float = 1.00f,
  val fresnelAmount: Float = 0.60f,
  val troughAO: Float = 0.30f,
  val capillaryAmount: Float = 0.35f,
  val macroVarAmount: Float = 0.35f,
  val exposure: Float = 1.05f
)

data class OceanPreset(
  val key: String,
  val label: String,
  val params: OceanParams
)

data class OceanHistoryEntry(
  val id: String,
  val savedAt: Long,
  val presetKey: String,
  val params: OceanParams
) {
  fun shortLabel(): String {
    val timeStr = SimpleDateFormat("HH:mm", Locale.US).format(Date(savedAt))
    val speedStr = String.format(Locale.US, "%.2f", params.shipSpeed).trimEnd('0').trimEnd('.')
    val hDeg = params.shipHeading.roundToInt().coerceIn(-180, 180)
    val hPrefix = if (hDeg > 0) "+" else ""
    return "$timeStr 船速$speedStr $hPrefix$hDeg°"
  }
}

val OCEAN_PRESETS = listOf(
  OceanPreset(
    key = "deepOcean",
    label = "遠洋・深海",
    params = OceanParams()
  ),
  OceanPreset(
    key = "tropicalShallow",
    label = "南国・浅瀬",
    params = OceanParams(
      scale = 14.0f,
      waterDepth = 1.35f,
      shallowColor = "#22C2C4",
      deepColor = "#095F7C",
      seabedColor = "#76B5A5",
      bigWaveHeight = 0.62f,
      waveFine = 1.20f,
      currentSpeed = 0.85f,
      rippleNoise = 1.10f,
      floatingFoam = 0.42f,
      vAngle = 18.0f,
      vMaxWidth = 0.36f,
      vSatDist = 0.48f,
      vThickness = 0.034f,
      vDecay = 1.05f,
      vNoise = 0.68f,
      vIntensity = 0.72f,
      propWidth = 0.028f,
      propIntensity = 0.82f,
      propNoise = 0.75f,
      propDecay = 0.88f,
      bowWidth = 0.032f,
      bowNoise = 0.58f,
      bowIntensity = 0.80f,
      sideWidth = 0.012f,
      sideNoise = 0.66f,
      sideIntensity = 0.68f,
      sunAzimuth = 225f,
      sunElevation = 56f,
      sunColor = "#FFFBF0",
      shipLength = 0.46f,
      shipWidth = 0.072f,
      shipHeading = 0f,
      shipSpeed = 0.55f,
      shipOffsetX = 0f,
      shipOffsetY = 0f,
      sssIntensity = 1.45f,
      specStrength = 1.15f,
      specSharpness = 1.25f,
      fresnelAmount = 0.85f,
      troughAO = 0.75f,
      capillaryAmount = 1.10f,
      macroVarAmount = 1.20f,
      exposure = 1.12f
    )
  ),
  OceanPreset(
    key = "stormyNorth",
    label = "荒海・北海",
    params = OceanParams(
      scale = 18.0f,
      waterDepth = 8.5f,
      shallowColor = "#36586B",
      deepColor = "#0C1824",
      seabedColor = "#1A2730",
      bigWaveHeight = 1.65f,
      waveFine = 0.90f,
      currentSpeed = 1.25f,
      rippleNoise = 1.25f,
      floatingFoam = 1.35f,
      vAngle = 21.0f,
      vMaxWidth = 0.46f,
      vSatDist = 0.52f,
      vThickness = 0.056f,
      vDecay = 1.15f,
      vNoise = 0.80f,
      vIntensity = 0.92f,
      propWidth = 0.038f,
      propIntensity = 1.00f,
      propNoise = 0.82f,
      propDecay = 0.95f,
      bowWidth = 0.052f,
      bowNoise = 0.72f,
      bowIntensity = 1.15f,
      sideWidth = 0.020f,
      sideNoise = 0.78f,
      sideIntensity = 0.92f,
      sunAzimuth = 335f,
      sunElevation = 28f,
      sunColor = "#D8E6F5",
      shipLength = 0.46f,
      shipWidth = 0.072f,
      shipHeading = 0f,
      shipSpeed = 0.90f,
      shipOffsetX = 0f,
      shipOffsetY = 0f,
      sssIntensity = 0.65f,
      specStrength = 0.80f,
      specSharpness = 0.78f,
      fresnelAmount = 1.25f,
      troughAO = 1.35f,
      capillaryAmount = 1.35f,
      macroVarAmount = 1.15f,
      exposure = 0.92f
    )
  ),
  OceanPreset(
    key = "sunsetCruise",
    label = "夕景・黄金海",
    params = OceanParams(
      scale = 16.0f,
      waterDepth = 6.0f,
      shallowColor = "#2B5F74",
      deepColor = "#071429",
      seabedColor = "#1E3040",
      bigWaveHeight = 0.95f,
      waveFine = 1.05f,
      currentSpeed = 0.95f,
      rippleNoise = 0.92f,
      floatingFoam = 0.58f,
      vAngle = 19.0f,
      vMaxWidth = 0.40f,
      vSatDist = 0.56f,
      vThickness = 0.040f,
      vDecay = 1.40f,
      vNoise = 0.62f,
      vIntensity = 0.82f,
      propWidth = 0.030f,
      propIntensity = 0.86f,
      propNoise = 0.70f,
      propDecay = 1.18f,
      bowWidth = 0.036f,
      bowNoise = 0.60f,
      bowIntensity = 0.90f,
      sideWidth = 0.013f,
      sideNoise = 0.65f,
      sideIntensity = 0.74f,
      sunAzimuth = 285f,
      sunElevation = 16f,
      sunColor = "#FFAA64",
      shipLength = 0.46f,
      shipWidth = 0.072f,
      shipHeading = 0f,
      shipSpeed = 0.70f,
      shipOffsetX = 0f,
      shipOffsetY = 0f,
      sssIntensity = 1.25f,
      specStrength = 1.45f,
      specSharpness = 1.15f,
      fresnelAmount = 1.20f,
      troughAO = 1.15f,
      capillaryAmount = 0.95f,
      macroVarAmount = 1.05f,
      exposure = 1.05f
    )
  )
)

object OceanPrefs {
  // Version rule (MAJOR.MINOR): increment MINOR on fixes/tweaks/UI polish;
  // increment MAJOR and reset MINOR to 0 on drastic architectural or engine overhauls.
  const val APP_VERSION = "v${BuildConfig.VERSION_NAME}"
  private const val PREFS_NAME = "ocean_wake_app_v5"
  private const val KEY_HISTORY = "saved_history_json_v1"
  const val MAX_HISTORY = 5

  fun normalizeHex(input: String, fallback: String): String {
    val clean = input.trim().removePrefix("#")
    return if (clean.length == 6 && clean.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
      "#${clean.uppercase(Locale.US)}"
    } else {
      fallback
    }
  }

  fun hexToFloatTriple(hex: String): FloatArray {
    val clean = normalizeHex(hex, "#000000").drop(1)
    return floatArrayOf(
      clean.substring(0, 2).toInt(16) / 255f,
      clean.substring(2, 4).toInt(16) / 255f,
      clean.substring(4, 6).toInt(16) / 255f
    )
  }

  fun load(context: Context): OceanParams {
    val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val d = OceanParams()
    return OceanParams(
      guideEnabled = p.getBoolean("guideEnabled", d.guideEnabled),
      scale = p.getFloat("scale", d.scale).coerceIn(4f, 42f),
      waterDepth = p.getFloat("waterDepth", d.waterDepth).coerceIn(0.2f, 12f),
      shallowColor = normalizeHex(p.getString("shallowColor", d.shallowColor) ?: d.shallowColor, d.shallowColor),
      deepColor = normalizeHex(p.getString("deepColor", d.deepColor) ?: d.deepColor, d.deepColor),
      seabedColor = normalizeHex(p.getString("seabedColor", d.seabedColor) ?: d.seabedColor, d.seabedColor),
      bigWaveHeight = p.getFloat("bigWaveHeight", d.bigWaveHeight).coerceIn(0f, 2.5f),
      waveFine = p.getFloat("waveFine", d.waveFine).coerceIn(0.3f, 2.5f),
      currentSpeed = p.getFloat("currentSpeed", d.currentSpeed).coerceIn(0f, 2.5f),
      rippleNoise = p.getFloat("rippleNoise", d.rippleNoise).coerceIn(0f, 2.5f),
      floatingFoam = p.getFloat("floatingFoam", d.floatingFoam).coerceIn(0f, 2f),
      vAngle = p.getFloat("vAngle", d.vAngle).coerceIn(5f, 45f),
      vMaxWidth = p.getFloat("vMaxWidth", d.vMaxWidth).coerceIn(0.05f, 0.90f),
      vSatDist = p.getFloat("vSatDist", d.vSatDist).coerceIn(0.10f, 1.50f),
      vThickness = p.getFloat("vThickness", d.vThickness).coerceIn(0.008f, 0.14f),
      vDecay = p.getFloat("vDecay", d.vDecay).coerceIn(0.15f, 3f),
      vNoise = p.getFloat("vNoise", d.vNoise).coerceIn(0f, 1f),
      vIntensity = p.getFloat("vIntensity", d.vIntensity).coerceIn(0f, 2f),
      propWidth = p.getFloat("propWidth", d.propWidth).coerceIn(0.006f, 0.14f),
      propIntensity = p.getFloat("propIntensity", d.propIntensity).coerceIn(0f, 2f),
      propNoise = p.getFloat("propNoise", d.propNoise).coerceIn(0f, 1f),
      propDecay = p.getFloat("propDecay", d.propDecay).coerceIn(0.10f, 3f),
      bowWidth = p.getFloat("bowWidth", d.bowWidth).coerceIn(0.010f, 0.14f),
      bowNoise = p.getFloat("bowNoise", d.bowNoise).coerceIn(0f, 1f),
      bowIntensity = p.getFloat("bowIntensity", d.bowIntensity).coerceIn(0f, 2f),
      sideWidth = p.getFloat("sideWidth", d.sideWidth).coerceIn(0.004f, 0.06f),
      sideNoise = p.getFloat("sideNoise", d.sideNoise).coerceIn(0f, 1f),
      sideIntensity = p.getFloat("sideIntensity", d.sideIntensity).coerceIn(0f, 2f),
      sunAzimuth = p.getFloat("sunAzimuth", d.sunAzimuth).coerceIn(0f, 360f),
      sunElevation = p.getFloat("sunElevation", d.sunElevation).coerceIn(5f, 85f),
      sunColor = normalizeHex(p.getString("sunColor", d.sunColor) ?: d.sunColor, d.sunColor),
      shipLength = p.getFloat("shipLength", d.shipLength).coerceIn(0.10f, 1.20f),
      shipWidth = p.getFloat("shipWidth", d.shipWidth).coerceIn(0.02f, 0.30f),
      shipHeading = p.getFloat("shipHeading", d.shipHeading).coerceIn(-180f, 180f),
      shipSpeed = p.getFloat("shipSpeed", d.shipSpeed).coerceIn(0f, 3f),
      shipOffsetX = p.getFloat("shipOffsetX", d.shipOffsetX).coerceIn(-1.5f, 1.5f),
      shipOffsetY = p.getFloat("shipOffsetY", d.shipOffsetY).coerceIn(-1.5f, 1.5f),
      sssIntensity = p.getFloat("sssIntensity", d.sssIntensity).coerceIn(0f, 2.5f),
      specStrength = p.getFloat("specStrength", d.specStrength).coerceIn(0f, 2.5f),
      specSharpness = p.getFloat("specSharpness", d.specSharpness).coerceIn(0.3f, 2.5f),
      fresnelAmount = p.getFloat("fresnelAmount", d.fresnelAmount).coerceIn(0f, 2f),
      troughAO = p.getFloat("troughAO", d.troughAO).coerceIn(0f, 2f),
      capillaryAmount = p.getFloat("capillaryAmount", d.capillaryAmount).coerceIn(0f, 2.5f),
      macroVarAmount = p.getFloat("macroVarAmount", d.macroVarAmount).coerceIn(0f, 2f),
      exposure = p.getFloat("exposure", d.exposure).coerceIn(0.4f, 2.2f)
    )
  }

  fun save(context: Context, params: OceanParams) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
      .putBoolean("guideEnabled", params.guideEnabled)
      .putFloat("scale", params.scale)
      .putFloat("waterDepth", params.waterDepth)
      .putString("shallowColor", params.shallowColor)
      .putString("deepColor", params.deepColor)
      .putString("seabedColor", params.seabedColor)
      .putFloat("bigWaveHeight", params.bigWaveHeight)
      .putFloat("waveFine", params.waveFine)
      .putFloat("currentSpeed", params.currentSpeed)
      .putFloat("rippleNoise", params.rippleNoise)
      .putFloat("floatingFoam", params.floatingFoam)
      .putFloat("vAngle", params.vAngle)
      .putFloat("vMaxWidth", params.vMaxWidth)
      .putFloat("vSatDist", params.vSatDist)
      .putFloat("vThickness", params.vThickness)
      .putFloat("vDecay", params.vDecay)
      .putFloat("vNoise", params.vNoise)
      .putFloat("vIntensity", params.vIntensity)
      .putFloat("propWidth", params.propWidth)
      .putFloat("propIntensity", params.propIntensity)
      .putFloat("propNoise", params.propNoise)
      .putFloat("propDecay", params.propDecay)
      .putFloat("bowWidth", params.bowWidth)
      .putFloat("bowNoise", params.bowNoise)
      .putFloat("bowIntensity", params.bowIntensity)
      .putFloat("sideWidth", params.sideWidth)
      .putFloat("sideNoise", params.sideNoise)
      .putFloat("sideIntensity", params.sideIntensity)
      .putFloat("sunAzimuth", params.sunAzimuth)
      .putFloat("sunElevation", params.sunElevation)
      .putString("sunColor", params.sunColor)
      .putFloat("shipLength", params.shipLength)
      .putFloat("shipWidth", params.shipWidth)
      .putFloat("shipHeading", params.shipHeading)
      .putFloat("shipSpeed", params.shipSpeed)
      .putFloat("shipOffsetX", params.shipOffsetX)
      .putFloat("shipOffsetY", params.shipOffsetY)
      .putFloat("sssIntensity", params.sssIntensity)
      .putFloat("specStrength", params.specStrength)
      .putFloat("specSharpness", params.specSharpness)
      .putFloat("fresnelAmount", params.fresnelAmount)
      .putFloat("troughAO", params.troughAO)
      .putFloat("capillaryAmount", params.capillaryAmount)
      .putFloat("macroVarAmount", params.macroVarAmount)
      .putFloat("exposure", params.exposure)
      .apply()
  }

  fun toJsonObject(params: OceanParams): JSONObject {
    return JSONObject().apply {
      put("appVersion", APP_VERSION)
      put("guideEnabled", params.guideEnabled)
      put("scale", params.scale.toDouble())
      put("waterDepth", params.waterDepth.toDouble())
      put("shallowColor", params.shallowColor)
      put("deepColor", params.deepColor)
      put("seabedColor", params.seabedColor)
      put("bigWaveHeight", params.bigWaveHeight.toDouble())
      put("waveFine", params.waveFine.toDouble())
      put("currentSpeed", params.currentSpeed.toDouble())
      put("rippleNoise", params.rippleNoise.toDouble())
      put("floatingFoam", params.floatingFoam.toDouble())
      put("vAngle", params.vAngle.toDouble())
      put("vMaxWidth", params.vMaxWidth.toDouble())
      put("vSatDist", params.vSatDist.toDouble())
      put("vThickness", params.vThickness.toDouble())
      put("vDecay", params.vDecay.toDouble())
      put("vNoise", params.vNoise.toDouble())
      put("vIntensity", params.vIntensity.toDouble())
      put("propWidth", params.propWidth.toDouble())
      put("propIntensity", params.propIntensity.toDouble())
      put("propNoise", params.propNoise.toDouble())
      put("propDecay", params.propDecay.toDouble())
      put("bowWidth", params.bowWidth.toDouble())
      put("bowNoise", params.bowNoise.toDouble())
      put("bowIntensity", params.bowIntensity.toDouble())
      put("sideWidth", params.sideWidth.toDouble())
      put("sideNoise", params.sideNoise.toDouble())
      put("sideIntensity", params.sideIntensity.toDouble())
      put("sunAzimuth", params.sunAzimuth.roundToInt())
      put("sunElevation", params.sunElevation.roundToInt())
      put("sunColor", params.sunColor)
      put("shipLength", params.shipLength.toDouble())
      put("shipWidth", params.shipWidth.toDouble())
      put("shipHeading", params.shipHeading.roundToInt())
      put("shipSpeed", params.shipSpeed.toDouble())
      put("shipOffsetX", params.shipOffsetX.toDouble())
      put("shipOffsetY", params.shipOffsetY.toDouble())
      put("sssIntensity", params.sssIntensity.toDouble())
      put("specStrength", params.specStrength.toDouble())
      put("specSharpness", params.specSharpness.toDouble())
      put("fresnelAmount", params.fresnelAmount.toDouble())
      put("troughAO", params.troughAO.toDouble())
      put("capillaryAmount", params.capillaryAmount.toDouble())
      put("macroVarAmount", params.macroVarAmount.toDouble())
      put("exposure", params.exposure.toDouble())
    }
  }

  fun toJson(params: OceanParams): String = toJsonObject(params).toString(2)

  // Accepts any appVersion (or missing appVersion) and falls back to defaults for missing keys.
  fun fromJsonObject(obj: JSONObject?): OceanParams {
    val d = OceanParams()
    if (obj == null) return d
    fun f(key: String, fallback: Float, min: Float, max: Float): Float {
      val v = if (obj.has(key) && !obj.isNull(key)) obj.optDouble(key, fallback.toDouble()) else fallback.toDouble()
      return (if (v.isFinite()) v.toFloat() else fallback).coerceIn(min, max)
    }
    fun s(key: String, fallback: String): String {
      return if (obj.has(key) && !obj.isNull(key)) normalizeHex(obj.optString(key, fallback), fallback) else fallback
    }
    return OceanParams(
      guideEnabled = if (obj.has("guideEnabled") && !obj.isNull("guideEnabled")) obj.optBoolean("guideEnabled", d.guideEnabled) else d.guideEnabled,
      scale = f("scale", d.scale, 4f, 42f),
      waterDepth = f("waterDepth", d.waterDepth, 0.2f, 12f),
      shallowColor = s("shallowColor", d.shallowColor),
      deepColor = s("deepColor", d.deepColor),
      seabedColor = s("seabedColor", d.seabedColor),
      bigWaveHeight = f("bigWaveHeight", d.bigWaveHeight, 0f, 2.5f),
      waveFine = f("waveFine", d.waveFine, 0.3f, 2.5f),
      currentSpeed = f("currentSpeed", d.currentSpeed, 0f, 2.5f),
      rippleNoise = f("rippleNoise", d.rippleNoise, 0f, 2.5f),
      floatingFoam = f("floatingFoam", d.floatingFoam, 0f, 2f),
      vAngle = f("vAngle", d.vAngle, 5f, 45f),
      vMaxWidth = f("vMaxWidth", d.vMaxWidth, 0.05f, 0.90f),
      vSatDist = f("vSatDist", d.vSatDist, 0.10f, 1.50f),
      vThickness = f("vThickness", d.vThickness, 0.008f, 0.14f),
      vDecay = f("vDecay", d.vDecay, 0.15f, 3f),
      vNoise = f("vNoise", d.vNoise, 0f, 1f),
      vIntensity = f("vIntensity", d.vIntensity, 0f, 2f),
      propWidth = f("propWidth", d.propWidth, 0.006f, 0.14f),
      propIntensity = f("propIntensity", d.propIntensity, 0f, 2f),
      propNoise = f("propNoise", d.propNoise, 0f, 1f),
      propDecay = f("propDecay", d.propDecay, 0.10f, 3f),
      bowWidth = f("bowWidth", d.bowWidth, 0.010f, 0.14f),
      bowNoise = f("bowNoise", d.bowNoise, 0f, 1f),
      bowIntensity = f("bowIntensity", d.bowIntensity, 0f, 2f),
      sideWidth = f("sideWidth", d.sideWidth, 0.004f, 0.06f),
      sideNoise = f("sideNoise", d.sideNoise, 0f, 1f),
      sideIntensity = f("sideIntensity", d.sideIntensity, 0f, 2f),
      sunAzimuth = f("sunAzimuth", d.sunAzimuth, 0f, 360f),
      sunElevation = f("sunElevation", d.sunElevation, 5f, 85f),
      sunColor = s("sunColor", d.sunColor),
      shipLength = f("shipLength", d.shipLength, 0.10f, 1.20f),
      shipWidth = f("shipWidth", d.shipWidth, 0.02f, 0.30f),
      shipHeading = f("shipHeading", d.shipHeading, -180f, 180f),
      shipSpeed = f("shipSpeed", d.shipSpeed, 0f, 3f),
      shipOffsetX = f("shipOffsetX", d.shipOffsetX, -1.5f, 1.5f),
      shipOffsetY = f("shipOffsetY", d.shipOffsetY, -1.5f, 1.5f),
      sssIntensity = f("sssIntensity", d.sssIntensity, 0f, 2.5f),
      specStrength = f("specStrength", d.specStrength, 0f, 2.5f),
      specSharpness = f("specSharpness", d.specSharpness, 0.3f, 2.5f),
      fresnelAmount = f("fresnelAmount", d.fresnelAmount, 0f, 2f),
      troughAO = f("troughAO", d.troughAO, 0f, 2f),
      capillaryAmount = f("capillaryAmount", d.capillaryAmount, 0f, 2.5f),
      macroVarAmount = f("macroVarAmount", d.macroVarAmount, 0f, 2f),
      exposure = f("exposure", d.exposure, 0.4f, 2.2f)
    )
  }

  fun loadHistory(context: Context): List<OceanHistoryEntry> {
    val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString(KEY_HISTORY, null) ?: return emptyList()
    return try {
      val arr = JSONArray(raw)
      val out = mutableListOf<OceanHistoryEntry>()
      for (i in 0 until arr.length()) {
        if (out.size >= MAX_HISTORY) break
        val item = arr.optJSONObject(i) ?: continue
        val now = System.currentTimeMillis()
        val id = item.optString("id", "h_${now}_$i").ifBlank { "h_${now}_$i" }
        val savedAt = item.optLong("savedAt", now)
        val presetKey = item.optString("presetKey", "deepOcean").ifBlank { "deepOcean" }
        val paramsObj = item.optJSONObject("params")
        out.add(
          OceanHistoryEntry(
            id = id,
            savedAt = savedAt,
            presetKey = presetKey,
            params = fromJsonObject(paramsObj)
          )
        )
      }
      out
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun saveHistory(context: Context, entries: List<OceanHistoryEntry>) {
    val arr = JSONArray()
    entries.take(MAX_HISTORY).forEach { e ->
      arr.put(JSONObject().apply {
        put("id", e.id)
        put("savedAt", e.savedAt)
        put("presetKey", e.presetKey)
        put("params", toJsonObject(e.params))
      })
    }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_HISTORY, arr.toString())
      .apply()
  }
}
