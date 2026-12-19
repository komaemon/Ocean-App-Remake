package com.example

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.os.SystemClock
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Native OpenGL ES 2.0 renderer executing the exact same ocean + 4-part ship wake GLSL shader
 * as index.html so the Android preview matches the iPad Pro WebGL 1.0 PWA pixel-for-pixel.
 */
class OceanRenderer : GLSurfaceView.Renderer {

  @Volatile
  var params: OceanParams = OceanParams()

  private var programId = 0
  private var vertexBuffer: FloatBuffer? = null
  private var attrPosLoc = -1

  private var uViewLoc = -1
  private var uScrollsLoc = -1
  private var uColorsDepthLoc = -1
  private var uShallowColorLoc = -1
  private var uDeepColorLoc = -1
  private var uSeabedColorLoc = -1
  private var uSunColorLoc = -1
  private var uSunDirLoc = -1
  private var uWaveLoc = -1
  private var uShipLoc = -1
  private var uShipPosLoc = -1
  private var uV1Loc = -1
  private var uV2Loc = -1
  private var uPropBowLoc = -1
  private var uBowSideLoc = -1
  private var uSideIntensityLoc = -1
  private var uOptics1Loc = -1
  private var uOptics2Loc = -1

  private var surfaceWidth = 1
  private var surfaceHeight = 1
  private var simTime = 0f
  private var oceanUvX = 0f
  private var oceanUvY = 0f
  private var wakeAdvectAft = 0f
  private var lastFrameMs = 0L

  override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
    GLES20.glClearColor(0.012f, 0.075f, 0.149f, 1.0f)
    GLES20.glDisable(GLES20.GL_DEPTH_TEST)
    GLES20.glDisable(GLES20.GL_BLEND)

    val quadCoords = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
    vertexBuffer = ByteBuffer.allocateDirect(quadCoords.size * 4)
      .order(ByteOrder.nativeOrder())
      .asFloatBuffer()
      .apply {
        put(quadCoords)
        position(0)
      }

    val vs = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
    val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
    programId = GLES20.glCreateProgram().also { prog ->
      GLES20.glAttachShader(prog, vs)
      GLES20.glAttachShader(prog, fs)
      GLES20.glLinkProgram(prog)
      val status = IntArray(1)
      GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, status, 0)
      if (status[0] == 0) Log.e(TAG, "Program link failed: ${GLES20.glGetProgramInfoLog(prog)}")
      GLES20.glDeleteShader(vs)
      GLES20.glDeleteShader(fs)
    }

    attrPosLoc = GLES20.glGetAttribLocation(programId, "aPosition")
    uViewLoc = GLES20.glGetUniformLocation(programId, "uView")
    uScrollsLoc = GLES20.glGetUniformLocation(programId, "uScrolls")
    uColorsDepthLoc = GLES20.glGetUniformLocation(programId, "uColorsDepth")
    uShallowColorLoc = GLES20.glGetUniformLocation(programId, "uShallowColor")
    uDeepColorLoc = GLES20.glGetUniformLocation(programId, "uDeepColor")
    uSeabedColorLoc = GLES20.glGetUniformLocation(programId, "uSeabedColor")
    uSunColorLoc = GLES20.glGetUniformLocation(programId, "uSunColor")
    uSunDirLoc = GLES20.glGetUniformLocation(programId, "uSunDir")
    uWaveLoc = GLES20.glGetUniformLocation(programId, "uWave")
    uShipLoc = GLES20.glGetUniformLocation(programId, "uShip")
    uShipPosLoc = GLES20.glGetUniformLocation(programId, "uShipPos")
    uV1Loc = GLES20.glGetUniformLocation(programId, "uV1")
    uV2Loc = GLES20.glGetUniformLocation(programId, "uV2")
    uPropBowLoc = GLES20.glGetUniformLocation(programId, "uPropBow")
    uBowSideLoc = GLES20.glGetUniformLocation(programId, "uBowSide")
    uSideIntensityLoc = GLES20.glGetUniformLocation(programId, "uSideIntensity")
    uOptics1Loc = GLES20.glGetUniformLocation(programId, "uOptics1")
    uOptics2Loc = GLES20.glGetUniformLocation(programId, "uOptics2")

    lastFrameMs = SystemClock.uptimeMillis()
  }

  override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
    surfaceWidth = max(1, width)
    surfaceHeight = max(1, height)
    GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
  }

  override fun onDrawFrame(gl: GL10?) {
    if (programId == 0) return

    val nowMs = SystemClock.uptimeMillis()
    val dt = if (lastFrameMs == 0L) 0f else min(max((nowMs - lastFrameMs) * 0.001f, 0f), 0.1f)
    lastFrameMs = nowMs

    val p = params
    // Unified angle basis: 0°=LEFT (-X), clockwise positive (+90°=UP, ±180°=RIGHT, -90°=DOWN)
    val shipRad = ((p.shipHeading - 90f) * (PI / 180.0)).toFloat()
    val shipFx = sin(shipRad.toDouble()).toFloat()
    val shipFy = cos(shipRad.toDouble()).toFloat()

    // Single unified flow source: ocean ALWAYS scrolls strictly opposite shipHeading (aft toward stern)
    val effSpeed = max(0f, p.shipSpeed * p.currentSpeed)
    val flowSpeedScr = effSpeed * 0.16f
    val seaFlowVelX = -shipFx * flowSpeedScr
    val seaFlowVelY = -shipFy * flowSpeedScr

    oceanUvX -= seaFlowVelX * dt
    oceanUvY -= seaFlowVelY * dt
    wakeAdvectAft += flowSpeedScr * dt
    simTime += (0.45f + effSpeed * 0.55f) * dt

    val elevRad = p.sunElevation * (PI / 180.0)
    val azimRad = p.sunAzimuth * (PI / 180.0)
    val cosE = cos(elevRad)

    val shallow = OceanPrefs.hexToFloatTriple(p.shallowColor)
    val deep = OceanPrefs.hexToFloatTriple(p.deepColor)
    val seabed = OceanPrefs.hexToFloatTriple(p.seabedColor)
    val sunCol = OceanPrefs.hexToFloatTriple(p.sunColor)

    GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
    GLES20.glUseProgram(programId)

    GLES20.glUniform4f(uViewLoc, surfaceWidth.toFloat(), surfaceHeight.toFloat(), simTime, p.scale)
    GLES20.glUniform4f(uScrollsLoc, oceanUvX, oceanUvY, wakeAdvectAft, effSpeed)
    GLES20.glUniform4f(uColorsDepthLoc, p.waterDepth, effSpeed, if (p.guideEnabled) 1f else 0f, shipRad + PI.toFloat())

    GLES20.glUniform3f(uShallowColorLoc, shallow[0], shallow[1], shallow[2])
    GLES20.glUniform3f(uDeepColorLoc, deep[0], deep[1], deep[2])
    GLES20.glUniform3f(uSeabedColorLoc, seabed[0], seabed[1], seabed[2])
    GLES20.glUniform3f(uSunColorLoc, sunCol[0], sunCol[1], sunCol[2])
    GLES20.glUniform3f(
      uSunDirLoc,
      (cosE * sin(azimRad)).toFloat(),
      (cosE * cos(azimRad)).toFloat(),
      sin(elevRad).toFloat()
    )

    GLES20.glUniform4f(uWaveLoc, p.bigWaveHeight, p.waveFine, p.rippleNoise, p.floatingFoam)
    GLES20.glUniform4f(uShipLoc, p.shipLength, p.shipWidth, shipRad, p.shipSpeed)
    GLES20.glUniform2f(uShipPosLoc, p.shipOffsetX, p.shipOffsetY)

    GLES20.glUniform4f(uV1Loc, (p.vAngle * (PI / 180.0)).toFloat(), p.vMaxWidth, p.vSatDist, p.vThickness)
    GLES20.glUniform4f(uV2Loc, p.vDecay, p.vNoise, p.vIntensity, p.propWidth)
    GLES20.glUniform4f(uPropBowLoc, p.propIntensity, p.propNoise, p.propDecay, p.bowWidth)
    GLES20.glUniform4f(uBowSideLoc, p.bowNoise, p.bowIntensity, p.sideWidth, p.sideNoise)
    GLES20.glUniform1f(uSideIntensityLoc, p.sideIntensity)
    GLES20.glUniform4f(uOptics1Loc, p.sssIntensity, p.specStrength, p.specSharpness, p.fresnelAmount)
    GLES20.glUniform4f(uOptics2Loc, p.troughAO, p.capillaryAmount, p.macroVarAmount, p.exposure)

    vertexBuffer?.let { buf ->
      buf.position(0)
      GLES20.glEnableVertexAttribArray(attrPosLoc)
      GLES20.glVertexAttribPointer(attrPosLoc, 2, GLES20.GL_FLOAT, false, 0, buf)
      GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
      GLES20.glDisableVertexAttribArray(attrPosLoc)
    }
  }

  private fun compileShader(type: Int, source: String): Int {
    val shader = GLES20.glCreateShader(type)
    GLES20.glShaderSource(shader, source)
    GLES20.glCompileShader(shader)
    val status = IntArray(1)
    GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
    if (status[0] == 0) {
      Log.e(TAG, "Shader compile error: ${GLES20.glGetShaderInfoLog(shader)}")
      GLES20.glDeleteShader(shader)
      return 0
    }
    return shader
  }

  companion object {
    private const val TAG = "OceanRenderer"

    private const val VERTEX_SHADER = """
      attribute vec2 aPosition;
      varying vec2 vUv;

      void main() {
        vUv = aPosition * 0.5 + 0.5;
        gl_Position = vec4(aPosition, 0.0, 1.0);
      }
    """

    private const val FRAGMENT_SHADER = """
      #ifdef GL_FRAGMENT_PRECISION_HIGH
        precision highp float;
      #else
        precision mediump float;
      #endif

      varying vec2 vUv;

      uniform vec4  uView;
      uniform vec4  uScrolls;
      uniform vec4  uColorsDepth;

      uniform vec3  uShallowColor;
      uniform vec3  uDeepColor;
      uniform vec3  uSeabedColor;
      uniform vec3  uSunColor;
      uniform vec3  uSunDir;

      uniform vec4  uWave;
      uniform vec4  uShip;
      uniform vec2  uShipPos;

      uniform vec4  uV1;
      uniform vec4  uV2;
      uniform vec4  uPropBow;
      uniform vec4  uBowSide;
      uniform float uSideIntensity;
      uniform vec4  uOptics1;
      uniform vec4  uOptics2;

      const mat2 ROT_1 = mat2( 0.84147, -0.54030,  0.54030,  0.84147);
      const mat2 ROT_2 = mat2( 0.58168,  0.81342, -0.81342,  0.58168);
      const mat2 ROT_3 = mat2(-0.73737,  0.67549, -0.67549, -0.73737);
      const mat2 ROT_4 = mat2( 0.36236, -0.93204,  0.93204,  0.36236);
      const mat2 ROT_5 = mat2(-0.91113, -0.41212,  0.41212, -0.91113);
      const mat2 ROT_CROSS_P = mat2( 0.74314, -0.66913,  0.66913,  0.74314);
      const mat2 ROT_CROSS_N = mat2( 0.66913,  0.74314, -0.74314,  0.66913);

      float hash21(vec2 p) {
        vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
        p3 += dot(p3, p3.yzx + 33.33);
        return fract((p3.x + p3.y) * p3.z);
      }

      float smoothAbs(float x, float k) {
        return sqrt(x * x + k * k) - k;
      }

      float softMin(float a, float b, float k) {
        float h = clamp(0.5 + 0.5 * (b - a) / max(0.0001, k), 0.0, 1.0);
        return mix(b, a, h) - k * h * (1.0 - h);
      }

      float lpFade(float freq, float pxW, float lo, float hi) {
        return 1.0 - smoothstep(lo, hi, freq * pxW);
      }

      float vnoise(vec2 p) {
        vec2 i = floor(p);
        vec2 f = fract(p);
        vec2 u = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
        float a = hash21(i);
        float b = hash21(i + vec2(1.0, 0.0));
        float c = hash21(i + vec2(0.0, 1.0));
        float d = hash21(i + vec2(1.0, 1.0));
        return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
      }

      vec3 vnoiseGrad(vec2 p) {
        vec2 i = floor(p);
        vec2 f = fract(p);
        vec2 u = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
        vec2 du = 30.0 * f * f * (f * (f - 2.0) + 1.0);
        float a = hash21(i);
        float b = hash21(i + vec2(1.0, 0.0));
        float c = hash21(i + vec2(0.0, 1.0));
        float d = hash21(i + vec2(1.0, 1.0));
        float k1 = b - a;
        float k2 = c - a;
        float k3 = a - b - c + d;
        return vec3(a + k1 * u.x + k2 * u.y + k3 * u.x * u.y,
                    du * vec2(k1 + k3 * u.y, k2 + k3 * u.x));
      }

      float ridgeNoise(vec2 p) {
        float n = vnoise(p);
        float d = n * 2.0 - 1.0;
        float r = clamp(1.0 - smoothAbs(d, 0.18) / 0.836, 0.0, 1.0);
        return r * r * (3.0 - 2.0 * r);
      }

      float hullHalfWidthAt(float y, float halfL, float halfW) {
        float u = clamp(y / max(0.005, halfL), -1.0, 1.0);
        if (u >= 0.0) {
          return halfW * pow(max(0.0, 1.0 - u), 0.56);
        }
        return halfW * (0.64 + 0.36 * smoothstep(-1.0, -0.18, u));
      }

      vec2 macroVariation(vec2 p, float t) {
        float m1 = vnoise(ROT_1 * (p * 0.092) + vec2(t * 0.025 + 13.7, -t * 0.018 + 7.3));
        float m2 = vnoise(ROT_3 * (p * 0.21)  + vec2(-t * 0.032 + 29.1, t * 0.021 + 41.9));
        return vec2(smoothstep(0.14, 0.88, m1 * 0.65 + m2 * 0.35),
                    smoothstep(0.18, 0.86, m2 * 0.60 + m1 * 0.40));
      }

      float computeCurrentStreaks(vec2 worldPos, vec2 shipFwd, vec2 shipRight, float t, float pxWorld) {
        vec2 fp = vec2(dot(worldPos, shipRight), dot(worldPos, shipFwd));
        float warpX = (vnoise(ROT_2 * (fp * 0.21) + vec2(19.4, t * 0.015 + 5.7)) - 0.5) * 1.9;
        float warpY = (vnoise(ROT_4 * (fp * 0.17) + vec2(8.3, -t * 0.012 + 33.1)) - 0.5) * 1.2;
        float s1 = vnoise(vec2(fp.x * 0.88 + warpX, fp.y * 0.15 + warpY * 0.35 + t * 0.025) + vec2(4.1, 17.9));
        float s2 = vnoise(vec2(fp.x * 1.95 - warpX * 0.72, fp.y * 0.26 - warpY * 0.25 - t * 0.018) + vec2(27.3, 11.2));
        float s2Fade = lpFade(1.95, pxWorld, 0.18, 0.46);
        float blend = mix(s1, s1 * 0.62 + s2 * 0.38, s2Fade);
        return smoothstep(0.24, 0.82, blend);
      }

      float oceanHeight(vec2 p, float t, float windEnergy, float pxWorld) {
        float fine = max(0.25, uWave.y);
        float ripAmt = uWave.z;
        vec2 sp = p * fine;

        vec2 warp = vec2(
          vnoise(ROT_2 * (sp * 0.34) + vec2(t * 0.09 + 11.3, -t * 0.06 + 23.7)),
          vnoise(ROT_4 * (sp * 0.37) + vec2(-t * 0.07 + 37.9, t * 0.11 + 5.1))
        ) - 0.5;
        vec2 wp = sp + warp * 0.58;

        vec2 sA = ROT_1 * (wp * 0.23) + vec2(7.1, 19.3); sA.x *= 0.48; sA.y *= 1.45;
        float longSwellA = sin(sA.y * 2.15 + t * 0.16 + vnoise(ROT_3 * (sA * 0.55) + vec2(15.2, 3.8)) * 1.8) * 0.5 + 0.5;
        vec2 sB = ROT_4 * (wp * 0.19) + vec2(31.7, 9.4); sB.x *= 0.62; sB.y *= 1.28;
        float longSwellB = ridgeNoise(sB * 0.85 + vec2(t * 0.09, -t * 0.14));

        vec2 p1 = ROT_1 * wp + vec2(17.1, 31.7); p1.x *= 0.56; p1.y *= 1.38;
        float w1 = ridgeNoise(p1 * 0.66 + vec2(0.0, t * 0.28));

        vec2 p2 = ROT_2 * wp + vec2(41.3, 13.9); p2.x *= 0.64; p2.y *= 1.24;
        float w2 = ridgeNoise(p2 * 1.11 + vec2(-t * 0.21, t * 0.34));

        float lpCC1 = lpFade(1.62 * fine, pxWorld, 0.22, 0.52);
        float lpCC2 = lpFade(2.48 * fine, pxWorld, 0.20, 0.46);
        float lpW3  = lpFade(2.17 * fine, pxWorld, 0.22, 0.50);
        float lpW4  = lpFade(3.83 * fine, pxWorld, 0.18, 0.42);
        float lpW5  = lpFade(7.20 * fine, pxWorld, 0.14, 0.36);

        vec2 pc1 = ROT_CROSS_P * (ROT_1 * wp) + vec2(53.2, 21.6); pc1.x *= 0.68; pc1.y *= 1.32;
        float cc1 = ridgeNoise(pc1 * 1.62 + vec2(t * 0.36, -t * 0.29));
        vec2 pc2 = ROT_CROSS_N * (ROT_1 * wp) + vec2(12.8, 47.5); pc2.x *= 0.72; pc2.y *= 1.26;
        float cc2 = ridgeNoise(pc2 * 2.48 + vec2(-t * 0.41, t * 0.33));

        vec2 p3 = ROT_3 * wp + vec2(29.3, 57.1); p3.x *= 0.78;
        float w3 = ridgeNoise(p3 * 2.17 + vec2(t * 0.48, -t * 0.26));

        vec2 p4 = ROT_4 * sp + vec2(61.4, 17.8);
        float w4 = ridgeNoise(p4 * 3.83 + vec2(-t * 0.62, -t * 0.41));

        vec2 p5 = ROT_5 * sp + vec2(23.9, 43.2);
        float w5 = vnoise(p5 * 7.20 + vec2(t * 0.86, t * 0.54));

        float longSwellH = (longSwellA * 0.55 + longSwellB * 0.45) * (0.34 * uWave.x);
        float swellH     = (w1 * 0.62 + w2 * 0.38) * (0.52 * uWave.x);
        float crossChopH = (cc1 * 0.56 * lpCC1 + cc2 * 0.44 * lpCC2) * (0.24 * mix(0.68, 1.24, windEnergy) * mix(0.32, 1.0, clamp(uWave.x, 0.0, 1.5)));
        float chopH      = (w3 * 0.60 * lpW3 + w4 * 0.40 * lpW4) * (0.24 * mix(0.75, 1.18, windEnergy) * mix(0.35, 1.0, clamp(uWave.x, 0.0, 1.5)));
        float ripH       = w5 * lpW5 * (0.14 * ripAmt * mix(0.80, 1.20, windEnergy));
        return longSwellH + swellH + crossChopH + chopH + ripH;
      }

      vec2 microCapillarySlope(vec2 p, float t, float pxWorld) {
        float fine = max(0.25, uWave.y);
        float capAmt = uOptics2.y;
        float nyq1 = lpFade(10.6 * fine, pxWorld, 0.14, 0.40);
        float nyq2 = lpFade(21.4 * fine, pxWorld, 0.12, 0.34);
        float nyq3 = lpFade(36.7 * fine, pxWorld, 0.10, 0.28);
        vec2 slope = vec2(0.0);
        if (nyq1 > 0.001) {
          vec3 g1 = vnoiseGrad(ROT_3 * (p * fine * 10.6) + vec2(t * 0.98 + 17.1, -t * 0.68 + 31.7));
          slope -= (g1.yz * ROT_3) * (0.056 * nyq1);
        }
        if (nyq2 > 0.001) {
          vec3 g2 = vnoiseGrad(ROT_5 * (p * fine * 21.4) + vec2(-t * 1.38 + 43.7, t * 0.92 + 11.3));
          slope -= (g2.yz * ROT_5) * (0.038 * nyq2);
        }
        if (nyq3 > 0.001) {
          vec3 g3 = vnoiseGrad(ROT_2 * (p * fine * 36.7) + vec2(t * 1.74 + 29.3, t * 1.21 + 57.1));
          slope -= (g3.yz * ROT_2) * (0.022 * nyq3);
        }
        return slope * uWave.z * capAmt;
      }

      float computeLacePattern(vec2 p, float t, float pxWorld) {
        float lp1 = lpFade(5.2,  pxWorld, 0.18, 0.46);
        float lp2 = lpFade(12.1, pxWorld, 0.14, 0.38);
        float lp3 = lpFade(24.8, pxWorld, 0.11, 0.32);
        vec2 warp = vec2(
          vnoise(ROT_1 * (p * 3.1) + vec2(9.2, t * 0.16)),
          vnoise(ROT_3 * (p * 3.3) + vec2(21.7, -t * 0.14))
        ) - 0.5;
        vec2 f1 = ROT_2 * (p * 5.2 + warp * 0.36)  + vec2(t * 0.28 + 14.3, -t * 0.21 + 7.9);
        vec2 f2 = ROT_4 * (p * 12.1 - warp * 0.28) + vec2(-t * 0.44 + 31.1, t * 0.37 + 19.4);
        vec2 f3 = ROT_1 * (p * 24.8) + vec2(t * 0.56 + 47.6,  t * 0.42 + 11.8);
        float webA = 1.0 - smoothAbs(vnoise(f1) * 2.0 - 1.0, 0.22) / 0.804;
        float webB = mix(0.5, 1.0 - smoothAbs(vnoise(f2) * 2.0 - 1.0, 0.24) / 0.788, lp2);
        float bubbles = mix(0.55, vnoise(f3), lp3);
        float m = clamp(webA * 0.56 + webB * 0.44, 0.0, 1.0);
        float lace = m * m;
        lace = lace * lace;
        float raw = smoothstep(0.18, 0.72, lace * (0.72 + 0.56 * bubbles));
        return mix(raw * 0.52, raw, lp1);
      }

      float wakeFoamTex(vec2 q, float qPx) {
        float lp2 = lpFade(4.65, qPx, 0.16, 0.44);
        float lp3 = lpFade(9.20, qPx, 0.12, 0.36);
        float n1 = vnoise(ROT_1 * q + vec2(11.7, 23.3));
        float web1 = clamp(1.0 - smoothAbs(vnoise(ROT_3 * (q * 2.15) + vec2(n1 * 0.55 + 7.4, 19.1)) * 2.0 - 1.0, 0.22) / 0.804, 0.0, 1.0);
        float web2 = mix(0.5, clamp(1.0 - smoothAbs(vnoise(ROT_4 * (q * 4.65) + vec2(-n1 * 0.35 + 31.2, 5.8)) * 2.0 - 1.0, 0.24) / 0.788, 0.0, 1.0), lp2);
        float specks = mix(0.5, vnoise(ROT_5 * (q * 9.20) + vec2(43.9, 13.7)), lp3);
        float lace = web1 * 0.50 + web2 * 0.34 + specks * 0.16;
        return clamp(lace * lace * 1.38 + specks * 0.20, 0.0, 1.0);
      }

      float wakeWaveHeight(vec2 sc, float advAft, float flowDrive, float tailScale) {
        float halfL = max(0.01, uShip.x * 0.5);
        float halfW = max(0.004, uShip.y * 0.5);
        float absX = sqrt(sc.x * sc.x + 0.000025);
        float sBow = halfL - sc.y;
        float sStern = -halfL - sc.y;
        float h = 0.0;

        float vInt = uV2.z;
        if (vInt > 0.001 && flowDrive > 0.001 && sBow > -0.045) {
          float tanA = tan(clamp(uV1.x, 0.05, 0.96));
          float maxW = max(0.02, uV1.y);
          float satD = max(0.04, uV1.z);
          float thick = max(0.004, uV1.w);
          float decayD = max(0.06, uV2.x);

          float pS = max(0.0, sBow);
          float qBow = sBow - advAft;
          float armOffset = mix(pS * tanA, maxW * (1.0 - exp(-pS / satD)), smoothstep(0.0, satD, pS));
          float armX = halfW * 0.34 + softMin(armOffset, maxW, 0.06);
          float effThick = thick * (0.48 + 0.55 * smoothstep(0.0, 0.44, pS));
          float vWarp = (vnoise(ROT_2 * vec2(absX * 12.0, qBow * 8.5) + vec2(11.4, 27.8)) - 0.5) * effThick * 0.28;
          float dSigned = absX - armX + vWarp;
          float fade = exp(-pS / decayD) * smoothstep(-0.038, 0.042, sBow);

          float crest = exp(-(dSigned * dSigned) / max(0.000022, effThick * effThick * 0.48));
          float trough = exp(-((dSigned + effThick * 0.85) * (dSigned + effThick * 0.85)) / max(0.000028, effThick * effThick * 0.78));
          float echelonEnv = exp(-max(0.0, absX - armX) * 16.0) * (1.0 - smoothstep(armX + effThick * 0.35, armX + effThick * 2.25, absX));
          float feather = sin((qBow - absX * 0.82) * 44.0);
          float cusps = sin(qBow * 32.0 + absX * 14.0) * 0.16 * smoothstep(armX * 1.06, armX * 0.22, absX);

          h += ((crest * 0.62 - trough * 0.34) * (0.76 + 0.24 * feather) + cusps * echelonEnv) * fade * vInt * flowDrive * 0.020;

          float d2 = absX - armX * 0.72 + vWarp * 0.65;
          float crest2 = exp(-(d2 * d2) / max(0.000018, effThick * effThick * 0.34));
          h += crest2 * fade * vInt * flowDrive * 0.0075;

          float dOut = max(0.0, absX - armX);
          float outerEnv = exp(-dOut * 11.5) * smoothstep(0.0, 0.075, dOut) * exp(-pS / (decayD * 1.15)) * smoothstep(-0.032, 0.048, sBow);
          float outerRip = sin((dOut * 88.0 - qBow * 36.0) + absX * 8.0) * 0.65 + sin(dOut * 140.0 - qBow * 54.0) * 0.35;
          h += outerRip * outerEnv * vInt * flowDrive * 0.0062;

          float inRatio = clamp(absX / max(0.01, armX), 0.0, 1.2);
          float innerEnv = (1.0 - smoothstep(0.78, 1.08, inRatio)) * smoothstep(0.01, 0.18, pS) * exp(-pS / (decayD * 1.05));
          float innerPhase = (qBow * 42.0) - sqrt(pS * pS + absX * absX * 1.35 + 0.0004) * 26.0;
          float innerRip = sin(innerPhase) * 0.62 + sin(qBow * 62.0 + absX * 30.0) * 0.38;
          h += innerRip * innerEnv * vInt * flowDrive * 0.0052;
        }

        float propInt = uPropBow.x;
        if (propInt > 0.001 && flowDrive > 0.001 && sStern > -0.045) {
          float pBaseW = max(0.004, uV2.w);
          float pDecayD = max(0.05, uPropBow.z);
          float pS = max(0.0, sStern);
          float qStern = sStern - advAft;
          float pSpread = pBaseW * (0.78 + 0.86 * sqrt(pS + 0.016));
          float pEnv = exp(-(sc.x * sc.x) / max(0.000036, pSpread * pSpread)) * exp(-pS / pDecayD) * smoothstep(-0.040, 0.036, sStern);
          float chop = (vnoise(vec2(sc.x * 84.0 + 5.1, qStern * 26.0 + 13.7)) - 0.5) * 1.2 + (vnoise(vec2(sc.x * 150.0 + 19.3, qStern * 56.0 + 7.9)) - 0.5) * 0.5;
          h += (-0.28 + chop * 0.90) * pEnv * propInt * flowDrive * 0.010;
        }

        float bowInt = uBowSide.y;
        if (bowInt > 0.001 && flowDrive > 0.001 && abs(sc.y - halfL) < 0.25) {
          float bW = max(0.006, uPropBow.w);
          float bowCurveY = halfL - (sc.x * sc.x) * tailScale / max(0.008, bW * 1.12);
          float dBow = sc.y - bowCurveY;
          float bowBoxFade = smoothstep(0.25, 0.14, abs(sc.y - halfL));
          float bowCrest = exp(-(dBow * dBow) / max(0.000022, (bW * 0.36) * (bW * 0.36)));
          float bowTrough = exp(-((dBow - bW * 0.44) * (dBow - bW * 0.44)) / max(0.000028, (bW * 0.48) * (bW * 0.48)));
          float bowLat = exp(-(sc.x * sc.x) / max(0.000065, (bW * 1.60) * (bW * 1.60)));
          h += (bowCrest * 0.85 - bowTrough * 0.30) * bowLat * bowBoxFade * bowInt * flowDrive * 0.018;
        }

        return h;
      }

      vec3 computeShipWakes(vec2 sc, float advAft, float flowDrive, float tailScale, float waveCrestMod, float pxScr) {
        float halfL = max(0.01, uShip.x * 0.5);
        float halfW = max(0.004, uShip.y * 0.5);
        float x = sc.x;
        float y = sc.y;
        float absX = abs(x);
        float softAbsX = sqrt(x * x + 0.000025);
        float sBow = halfL - y;
        float sStern = -halfL - y;
        float qBow = sBow - advAft;
        float qStern = sStern - advAft;

        float foamOut = 0.0;
        float subOut = 0.0;
        float ridgeOut = 0.0;

        float hullHW = hullHalfWidthAt(y, halfL, halfW);
        float insideHull = smoothstep(halfL + 0.014, halfL - 0.014, abs(y)) * smoothstep(hullHW + 0.012, hullHW - 0.012, absX);

        // 1. V-Wake
        float vInt = uV2.z;
        if (vInt > 0.001 && flowDrive > 0.001 && sBow > -0.045) {
          float tanA = tan(clamp(uV1.x, 0.05, 0.96));
          float maxW = max(0.02, uV1.y);
          float satD = max(0.04, uV1.z);
          float thick = max(0.004, uV1.w);
          float decayD = max(0.06, uV2.x);
          float vNoiseAmt = uV2.y;

          float pS = max(0.0, sBow);
          float linSpread = pS * tanA;
          float satBlend = smoothstep(0.0, satD, pS);
          float armOffset = mix(linSpread, maxW * (1.0 - exp(-pS / satD)), satBlend);
          float armX = halfW * 0.34 + softMin(armOffset, maxW, 0.06);

          float effThick = thick * (0.48 + 0.55 * smoothstep(0.0, 0.44, pS));
          float vWarp = (vnoise(ROT_2 * vec2(softAbsX * 14.0, qBow * 9.5) + vec2(11.4, 27.8)) - 0.5) * effThick * 0.42;
          float dSigned = softAbsX - armX + vWarp;
          float armWidth = mix(effThick * 1.06, effThick * 0.54, smoothstep(-effThick * 0.48, effThick * 0.48, dSigned));
          float armCore = exp(-(dSigned * dSigned) / max(0.000020, armWidth * armWidth));

          float feather = 0.5 + 0.5 * sin((qBow - softAbsX * 0.82) * 44.0);
          float armFade = exp(-pS / decayD) * smoothstep(-0.036, 0.044, sBow);

          vec2 vQ = vec2(x * 26.0, qBow * 24.0);
          float vTex = wakeFoamTex(vQ, pxScr * 26.0);
          float vLace = smoothstep(0.32, 0.84, vTex);
          float vNoiseMod = mix(smoothstep(0.14, 0.74, vTex), vLace, vNoiseAmt);

          float vWave = armCore * armFade * (0.58 + 0.42 * feather * feather) * (1.0 - insideHull * 0.85);
          subOut += vWave * vInt * flowDrive * 0.24;
          foamOut += vWave * vNoiseMod * waveCrestMod * vInt * flowDrive * 0.88;
          ridgeOut = 1.0 - (1.0 - ridgeOut) * (1.0 - clamp(vWave * vInt * flowDrive, 0.0, 1.0));

          float dArm2 = softAbsX - armX * 0.72 + vWarp * 0.65;
          float arm2 = exp(-(dArm2 * dArm2) / max(0.000018, (effThick * 0.56) * (effThick * 0.56))) * armFade * (1.0 - insideHull * 0.90);
          foamOut += arm2 * smoothstep(0.40, 0.86, vTex) * waveCrestMod * vInt * flowDrive * 0.40;
        }

        // 2. Center Prop Wash
        float propInt = uPropBow.x;
        if (propInt > 0.001 && flowDrive > 0.001 && sStern > -0.045) {
          float pBaseW = max(0.004, uV2.w);
          float pNoiseAmt = uPropBow.y;
          float pDecayD = max(0.05, uPropBow.z);

          float pS = max(0.0, sStern);
          float pSpread = pBaseW * (0.78 + 0.86 * sqrt(pS + 0.016));
          float distRatio = clamp(pS / max(0.18, pDecayD * 0.58), 0.0, 1.0);

          float meander = (vnoise(vec2(1.9, qStern * 4.2 + 7.1)) - 0.5) * pSpread * 0.50 * smoothstep(0.0, 0.24, pS);
          float px = x - meander;
          float absPx = sqrt(px * px + 0.000016);

          float pCore = exp(-(px * px) / max(0.000034, pSpread * pSpread));
          float edgeDist = absPx - pSpread * 0.76;
          float shearEdges = exp(-(edgeDist * edgeDist) / max(0.000020, (pSpread * 0.28) * (pSpread * 0.28)));
          float pFade = exp(-pS / pDecayD) * smoothstep(-0.040, 0.036, sStern);

          float lpPropFine = lpFade(145.0, pxScr, 0.16, 0.44);
          float lpPropSpeck = lpFade(215.0, pxScr, 0.14, 0.38);
          float streakFine = mix(0.5, vnoise(vec2(px * 145.0 + 13.7, qStern * 14.0 + 5.3)), lpPropFine);
          float streakMid  = vnoise(vec2(px * 66.0 + 29.1, qStern * 7.2 + 19.8));
          float cellWeb    = clamp(1.0 - smoothAbs(vnoise(ROT_3 * vec2(px * 42.0, qStern * 22.0) + vec2(37.4, 11.2)) * 2.0 - 1.0, 0.22) / 0.804, 0.0, 1.0);
          float microSpeck = mix(0.5, vnoise(vec2(px * 215.0 + 47.2, qStern * 40.0 + 23.6)), lpPropSpeck);

          float nearChurn  = smoothstep(0.18, 0.72, cellWeb * 0.46 + streakMid * 0.32 + microSpeck * 0.28);
          float farStreaks = smoothstep(0.40, 0.84, streakFine * 0.50 + streakMid * 0.26 + (cellWeb * cellWeb) * 0.38);
          float jetTex = mix(nearChurn, farStreaks, smoothstep(0.06, 0.66, distRatio));
          float pNoiseMod = mix(smoothstep(0.16, 0.72, cellWeb * 0.72 + streakFine * 0.28), jetTex, pNoiseAmt);

          float propEnv = (pCore * mix(0.95, 0.68, distRatio) + shearEdges * 0.38) * pFade * flowDrive * propInt;
          subOut += propEnv * mix(0.58, 0.22, distRatio) * (0.62 + 0.38 * streakMid);
          foamOut += propEnv * pNoiseMod * mix(0.88, 1.0, waveCrestMod) * 1.02;
          ridgeOut = 1.0 - (1.0 - ridgeOut) * (1.0 - clamp(propEnv * 0.75, 0.0, 1.0));
        }

        // 3. Bow Spray
        float bowInt = uBowSide.y;
        if (bowInt > 0.001 && flowDrive > 0.001 && abs(y - halfL) < 0.25) {
          float bW = max(0.006, uPropBow.w);
          float bNoiseAmt = uBowSide.x;

          float bowCurveY = halfL - (x * x) * tailScale / max(0.008, bW * 1.08);
          float bWarp = (vnoise(vec2(x * 22.0 + 7.3, qBow * 14.0 + 3.1)) - 0.5) * bW * 0.34;
          float dBow = (y - bowCurveY) + bWarp;
          float bowTrailW = mix(bW * 0.46 * tailScale, bW * 0.26, smoothstep(-bW * 0.30, bW * 0.30, dBow));
          float bowBand = exp(-(dBow * dBow) / max(0.000022, bowTrailW * bowTrailW));
          float bowLat = exp(-(x * x) / max(0.000065, (bW * 1.66) * (bW * 1.66)));
          float bowFrontTrim = smoothstep(-0.060 * tailScale, 0.014, dBow + bW * 0.52);
          float bowBoxFade = smoothstep(0.25, 0.14, abs(y - halfL));

          vec2 bQ = vec2(x * 34.0, qBow * 26.0);
          float bTex = wakeFoamTex(bQ, pxScr * 34.0);
          float bSpeck = mix(0.5, vnoise(vec2(bQ.x * 2.8 + 15.1, bQ.y * 2.2 + 27.4)), lpFade(95.0, pxScr, 0.14, 0.40));
          float bLace = smoothstep(0.28, 0.80, bTex * 0.78 + bSpeck * 0.28);
          float bNoiseMod = mix(smoothstep(0.14, 0.68, bTex), bLace, bNoiseAmt);

          float bowMask = bowBand * bowLat * bowFrontTrim * bowBoxFade * flowDrive * bowInt;
          subOut += bowMask * 0.34;
          foamOut += bowMask * bNoiseMod * (0.72 + 0.38 * waveCrestMod) * 1.08;
          ridgeOut = 1.0 - (1.0 - ridgeOut) * (1.0 - clamp(bowMask * 0.9, 0.0, 1.0));
        }

        // 4. Hull Side Foam
        if (uSideIntensity > 0.001 && flowDrive > 0.001 && abs(y) <= halfL + 0.060 * tailScale) {
          float sW = max(0.003, uBowSide.z);
          float sNoiseAmt = uBowSide.w;

          float aftBuild = smoothstep(halfL, -halfL, y);
          float effSW = sW * (0.74 + 0.60 * aftBuild);
          float sWarp = (vnoise(vec2(x * 32.0 + 19.7, qBow * 12.0 + 8.3)) - 0.5) * effSW * 0.38;
          float sdSide = (absX - hullHW) + sWarp;
          float sideBand = exp(-(sdSide * sdSide) / max(0.000016, effSW * effSW));
          float lenMask = smoothstep(-halfL - 0.048 * tailScale, -halfL + 0.022, y) * smoothstep(halfL + 0.026, halfL - 0.016, y);
          float sideBoxFade = smoothstep(halfL + 0.060 * tailScale, halfL + 0.020 * tailScale, abs(y));
          float outBias = mix(0.14, 1.0, smoothstep(-0.008, 0.009, absX - hullHW));

          vec2 sQ = vec2(x * 58.0, qBow * 22.0);
          float sTex = wakeFoamTex(sQ, pxScr * 58.0);
          float sStreak = mix(0.5, vnoise(vec2(sQ.x * 2.1 + 33.4, sQ.y * 0.65 + 11.9)), lpFade(122.0, pxScr, 0.14, 0.40));
          float sLace = smoothstep(0.32, 0.84, sTex * 0.68 + sStreak * 0.42);
          float sNoiseMod = mix(smoothstep(0.16, 0.72, sTex), sLace, sNoiseAmt);

          float sideMask = sideBand * lenMask * sideBoxFade * outBias * flowDrive * uSideIntensity;
          subOut += sideMask * 0.26;
          foamOut += sideMask * sNoiseMod * waveCrestMod * 0.96;
        }

        return vec3(clamp(foamOut, 0.0, 1.0), clamp(subOut, 0.0, 1.0), clamp(ridgeOut, 0.0, 1.0));
      }

      vec3 applyHullGuide(vec3 col, vec2 sc, float pxSize) {
        if (uColorsDepth.z < 0.5) return col;

        float halfL = max(0.01, uShip.x * 0.5);
        float halfW = max(0.004, uShip.y * 0.5);
        float absX = abs(sc.x);
        float y = sc.y;
        float hullHW = hullHalfWidthAt(y, halfL, halfW);

        float lineW = pxSize * 2.2;
        float guide = 0.0;

        if (abs(y) <= halfL + lineW) {
          float sideDist = abs(absX - hullHW);
          guide = max(guide, 1.0 - smoothstep(lineW * 0.45, lineW * 1.25, sideDist));
        }
        if (absX <= hullHalfWidthAt(-halfL, halfL, halfW) + lineW) {
          guide = max(guide, 1.0 - smoothstep(lineW * 0.45, lineW * 1.25, abs(y + halfL)));
        }
        if (abs(y) <= halfL + halfL * 0.14) {
          float dash = step(0.42, fract(y * 18.0));
          guide = max(guide, (1.0 - smoothstep(pxSize * 0.5, pxSize * 1.5, absX)) * (0.45 + 0.55 * dash) * 0.72);
        }
        if (absX <= halfW * 1.55) {
          guide = max(guide, (1.0 - smoothstep(pxSize * 0.5, pxSize * 1.5, abs(y))) * 0.65);
        }
        float dyChev = y - (halfL + 0.032);
        if (dyChev < 0.006 && dyChev > -0.022) {
          float chevDist = abs(absX - (-dyChev * 0.95));
          guide = max(guide, 1.0 - smoothstep(lineW * 0.4, lineW * 1.2, chevDist));
        }

        vec3 guideCol = vec3(0.18, 0.98, 0.42);
        return mix(col, guideCol, clamp(guide * 0.92, 0.0, 1.0));
      }

      void main() {
        vec2 res = uView.xy;
        float t = uView.z;
        float scale = uView.w;
        float minDim = min(res.x, res.y);
        float pxScr = 1.0 / max(1.0, minDim);
        float pxWorld = scale * pxScr;
        vec2 centered = (gl_FragCoord.xy - 0.5 * res) / minDim;

        float hRad = uShip.z;
        vec2 shipFwd   = vec2(sin(hRad), cos(hRad));
        vec2 shipRight = vec2(cos(hRad), -sin(hRad));
        vec2 shipRel   = centered - uShipPos;
        vec2 shipCoord = vec2(dot(shipRel, shipRight), dot(shipRel, shipFwd));

        float sssStr = uOptics1.x;
        float specStr = uOptics1.y;
        float specShp = uOptics1.z;
        float fresnelAmt = uOptics1.w;
        float aoAmt = uOptics2.x;
        float macroAmt = uOptics2.z;
        float exposure = uOptics2.w;

        vec2 worldPos = (centered + uScrolls.xy) * scale;
        vec2 macro = macroVariation(worldPos, t);
        float streak = computeCurrentStreaks(worldPos, shipFwd, shipRight, t, pxWorld);
        float macroTint = mix(0.5, clamp(macro.x * 0.78 + streak * 0.22, 0.0, 1.0), clamp(macroAmt, 0.0, 2.0));
        float windEnergy = mix(0.5, macro.y, clamp(macroAmt * 0.85, 0.0, 1.5));
        float slickCalm = smoothstep(0.55, 0.90, streak) * clamp(macroAmt, 0.0, 1.5);

        float advAft = uScrolls.z;
        float effFlow = uColorsDepth.y;
        float flowDrive = smoothstep(0.015, 0.34, effFlow) * clamp(0.28 + effFlow * 0.88, 0.0, 1.55);
        float tailScale = 1.0 + clamp(effFlow * 0.45, 0.0, 1.05);

        float eps = clamp(max(0.024 * (scale / 14.0), pxWorld * 1.85), 0.018, 0.11);
        float hxp = oceanHeight(worldPos + vec2(eps, 0.0), t, windEnergy, pxWorld);
        float hxm = oceanHeight(worldPos - vec2(eps, 0.0), t, windEnergy, pxWorld);
        float hyp = oceanHeight(worldPos + vec2(0.0, eps), t, windEnergy, pxWorld);
        float hym = oceanHeight(worldPos - vec2(0.0, eps), t, windEnergy, pxWorld);
        float h = (hxp + hxm + hyp + hym) * 0.25;
        vec2 oceanSlope = vec2(hxm - hxp, hym - hyp) / (2.0 * eps);

        float wEps = clamp(max(0.0055, pxScr * 2.2), 0.0055, 0.016);
        float whxp = wakeWaveHeight(shipCoord + vec2(wEps, 0.0), advAft, flowDrive, tailScale);
        float whxm = wakeWaveHeight(shipCoord - vec2(wEps, 0.0), advAft, flowDrive, tailScale);
        float whyp = wakeWaveHeight(shipCoord + vec2(0.0, wEps), advAft, flowDrive, tailScale);
        float whym = wakeWaveHeight(shipCoord - vec2(0.0, wEps), advAft, flowDrive, tailScale);
        float wh = (whxp + whxm + whyp + whym) * 0.25;
        vec2 wakeSlopeLocal = vec2(whxm - whxp, whym - whyp) / (2.0 * wEps);
        vec2 wakeSlopeWorld = (shipRight * wakeSlopeLocal.x + shipFwd * wakeSlopeLocal.y) * 1.45;

        vec2 microSlope = microCapillarySlope(worldPos, t, pxWorld);
        float reliefScale = mix(0.28, 0.42, windEnergy) * (1.0 - slickCalm * 0.14);
        vec2 softOceanSlope = oceanSlope / (1.0 + 0.06 * length(oceanSlope));
        vec3 N = normalize(vec3((softOceanSlope + microSlope) * reliefScale + wakeSlopeWorld, 1.0));

        vec3 V = vec3(0.0, 0.0, 1.0);
        vec3 L = normalize(uSunDir);
        vec3 H = normalize(L + V);

        float NdotL = max(dot(N, L), 0.0);
        float NdotV = max(dot(N, V), 0.0);
        float slopeMag = length(softOceanSlope);

        float denom = max(0.36, uWave.x * 0.92 + uWave.z * 0.25 + 0.14);
        float heightNorm = clamp((h + wh * 16.0) / denom, 0.0, 1.28);

        float waveCrestMod = mix(0.36, 1.24, smoothstep(0.08, 0.86, heightNorm + slopeMag * 0.22));

        vec3 wake = computeShipWakes(shipCoord, advAft, flowDrive, tailScale, waveCrestMod, pxScr);
        float wakeFoam = wake.x;
        float wakeSub  = wake.y;
        float wakeRidge = wake.z;

        float depth = max(0.05, uColorsDepth.x);
        float shallowVis = exp(-depth * 0.36);
        float seabedPattern = 0.72 + 0.28 * vnoise(ROT_2 * (worldPos * 0.45) + vec2(3.7, 15.2));
        vec3 seabedCol = uSeabedColor * seabedPattern;

        vec3 deepBase = mix(
          uDeepColor * mix(1.0, 0.76, clamp(macroAmt * 0.7, 0.0, 1.0)),
          uDeepColor * mix(1.0, 1.24, clamp(macroAmt * 0.7, 0.0, 1.0)),
          macroTint
        );
        vec3 shallowBase = mix(
          uShallowColor * mix(1.0, 0.82, clamp(macroAmt * 0.65, 0.0, 1.0)),
          uShallowColor * mix(1.0, 1.20, clamp(macroAmt * 0.65, 0.0, 1.0)),
          1.0 - macroTint * 0.45
        );
        vec3 bodyCol = mix(deepBase, shallowBase, clamp(shallowVis * 0.72 + smoothstep(0.40, 0.96, heightNorm) * 0.65, 0.0, 1.0));
        bodyCol = mix(bodyCol, seabedCol, clamp(shallowVis * 0.42 * (1.0 - smoothstep(0.24, 0.92, heightNorm)), 0.0, 0.55));
        bodyCol = mix(bodyCol, bodyCol * vec3(0.92, 1.05, 1.06), slickCalm * 0.24);

        vec3 aeratedCol = mix(uShallowColor * 1.15, mix(uShallowColor, uSunColor, 0.38), 0.48);
        bodyCol = mix(bodyCol, aeratedCol, wakeSub * 0.72);

        float sunElevFactor = clamp(L.z, 0.10, 1.0);
        float shadowMask = smoothstep(0.02, 0.96, NdotL);
        float lighting = mix(mix(0.26, 0.52, sunElevFactor), 1.22, shadowMask);
        float troughRaw = mix(0.66, 1.06, smoothstep(0.06, 0.72, heightNorm));
        float troughAO = max(0.18, mix(1.0, troughRaw, clamp(aoAmt, 0.0, 2.0)));
        vec3 col = bodyCol * lighting * troughAO * mix(vec3(0.80, 0.88, 0.98), uSunColor, 0.46);

        vec3 sssDir = normalize(L - N * 0.62);
        float sss = pow(max(dot(V, -sssDir), 0.0), 3.0);
        col += mix(uShallowColor, uSunColor, 0.22) * sss * sssStr * (smoothstep(0.32, 0.92, heightNorm) * 0.30 + wakeRidge * 0.16);

        vec3 skyCol = mix(vec3(0.24, 0.48, 0.72), uSunColor * 0.66 + vec3(0.16, 0.22, 0.30), 0.40);
        float fresnel = (0.025 + 0.975 * pow(1.0 - NdotV, 4.2)) * fresnelAmt * (1.0 + slickCalm * 0.28);
        col = mix(col, skyCol, clamp(fresnel * 0.66, 0.0, 0.78));

        float NdotH = max(dot(N, H), 0.0);
        float expBroad = 24.0 * mix(0.55, 1.65, clamp((specShp - 0.3) / 2.2, 0.0, 1.0));
        float expTight = 200.0 * specShp;
        float glint = (pow(NdotH, expBroad) * 0.22 + pow(NdotH, expTight) * 1.55) * mix(1.42, 0.86, sunElevFactor) * specStr;
        col += uSunColor * glint * (0.72 + 0.48 * smoothstep(0.16, 0.88, heightNorm) + wakeRidge * 0.42);

        float globalFoam = 0.0;
        if (uWave.w > 0.001) {
          float crestZone = smoothstep(0.44, 0.84, heightNorm + slopeMag * 0.14 + (windEnergy - 0.5) * 0.10);
          float foamScale = max(0.35, uWave.y * 0.9);
          float lace = computeLacePattern(worldPos * foamScale, t, pxWorld * foamScale);
          globalFoam = clamp(crestZone * lace * uWave.w, 0.0, 1.0);
        }

        float totalFoam = clamp(globalFoam + wakeFoam, 0.0, 1.0);
        if (totalFoam > 0.001) {
          vec3 foamDeepTint = mix(uDeepColor * 1.35 + vec3(0.14, 0.24, 0.30), uShallowColor * 0.92, 0.55);
          vec3 foamShadow = mix(foamDeepTint, uSunColor * 0.55, 0.22);
          vec3 foamSunlit = mix(vec3(0.92, 0.97, 0.99), uSunColor, 0.36);
          float foamLit = smoothstep(0.08, 0.90, NdotL) * mix(0.62, 1.08, smoothstep(0.06, 0.82, heightNorm));
          vec3 foamCol = mix(foamShadow, foamSunlit, clamp(foamLit, 0.0, 1.0));
          foamCol += uSunColor * pow(NdotH, 36.0 * specShp) * 0.35 * specStr * wakeFoam;
          col = mix(col, foamCol, totalFoam * 0.84);
        }

        float halfL = max(0.01, uShip.x * 0.5);
        float halfW = max(0.004, uShip.y * 0.5);
        float hHW = hullHalfWidthAt(shipCoord.y, halfL, halfW);
        if (abs(shipCoord.y) < halfL + 0.035 && abs(shipCoord.x) < hHW + 0.045) {
          float dHullX = max(0.0, abs(shipCoord.x) - hHW);
          float dHullY = max(0.0, abs(shipCoord.y) - halfL);
          float dHull = length(vec2(dHullX, dHullY));
          float shadowBoxFade = smoothstep(halfL + 0.035, halfL + 0.006, abs(shipCoord.y)) * smoothstep(hHW + 0.045, hHW + 0.010, abs(shipCoord.x));
          float shadow = exp(-(dHull * dHull) / 0.00032) * shadowBoxFade;
          col *= 1.0 - shadow * 0.22;
        }

        col *= exposure;
        col = (col * (2.51 * col + 0.03)) / (col * (2.43 * col + 0.59) + 0.14);
        col *= 1.0 - smoothstep(0.54, 0.94, length(vUv - 0.5)) * 0.06;

        col = applyHullGuide(col, shipCoord, pxScr);

        gl_FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
      }
    """
  }
}

class OceanGLSurfaceView(context: Context) : GLSurfaceView(context) {
  val renderer = OceanRenderer()

  init {
    setEGLContextClientVersion(2)
    setEGLConfigChooser(8, 8, 8, 0, 0, 0)
    preserveEGLContextOnPause = true
    setRenderer(renderer)
    renderMode = RENDERMODE_CONTINUOUSLY
  }

  override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
    super.onSizeChanged(w, h, oldw, oldh)
    if (w > 0 && h > 0) {
      val dpr = resources.displayMetrics.density
      if (dpr > 1.5f) {
        val ratio = 1.5f / dpr
        holder.setFixedSize(
          max(1, (w * ratio).roundToInt()),
          max(1, (h * ratio).roundToInt())
        )
      }
    }
  }
}
