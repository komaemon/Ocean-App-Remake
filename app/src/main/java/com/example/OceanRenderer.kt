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
  private var uV1Loc = -1
  private var uV2Loc = -1
  private var uPropBowLoc = -1
  private var uBowSideLoc = -1
  private var uSideIntensityLoc = -1

  private var surfaceWidth = 1
  private var surfaceHeight = 1
  private var simTime = 0f
  private var oceanUvX = 0f
  private var oceanUvY = 0f
  private var wakeAdvectAft = 0f
  private var wakeAdvectCross = 0f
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
    uV1Loc = GLES20.glGetUniformLocation(programId, "uV1")
    uV2Loc = GLES20.glGetUniformLocation(programId, "uV2")
    uPropBowLoc = GLES20.glGetUniformLocation(programId, "uPropBow")
    uBowSideLoc = GLES20.glGetUniformLocation(programId, "uBowSide")
    uSideIntensityLoc = GLES20.glGetUniformLocation(programId, "uSideIntensity")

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
    // Unified angle basis: 0°=UP (+Y), clockwise (90°=RIGHT, 180°=DOWN, 270°=LEFT)
    val shipRad = (p.shipHeading * (PI / 180.0)).toFloat()
    val shipFx = sin(shipRad.toDouble()).toFloat()
    val shipFy = cos(shipRad.toDouble()).toFloat()
    val shipRx = cos(shipRad.toDouble()).toFloat()
    val shipRy = -sin(shipRad.toDouble()).toFloat()

    // currentDir is relative offset to shipHeading so ocean flow ALWAYS rotates with heading
    val curRelRad = (p.currentDir * (PI / 180.0)).toFloat()
    val absCurRad = shipRad + curRelRad
    val curFx = sin(absCurRad.toDouble()).toFloat()
    val curFy = cos(absCurRad.toDouble()).toFloat()

    // Water velocity relative to hull in screen-normalized units/sec
    val waterVelX = (curFx * p.currentSpeed - shipFx * p.shipSpeed * 0.85f) * 0.16f
    val waterVelY = (curFy * p.currentSpeed - shipFy * p.shipSpeed * 0.85f) * 0.16f
    val relFlowMag = kotlin.math.hypot(waterVelX.toDouble(), waterVelY.toDouble()).toFloat() / 0.16f

    // Project water velocity into ship-local frame for 100% locked wake foam advection
    val localVelRight = waterVelX * shipRx + waterVelY * shipRy
    val localVelFwd = waterVelX * shipFx + waterVelY * shipFy

    oceanUvX -= waterVelX * dt
    oceanUvY -= waterVelY * dt
    wakeAdvectAft += (-localVelFwd) * dt
    wakeAdvectCross += localVelRight * dt
    simTime += (0.55f + relFlowMag * 0.48f) * dt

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
    GLES20.glUniform4f(uScrollsLoc, oceanUvX, oceanUvY, wakeAdvectAft, wakeAdvectCross)
    GLES20.glUniform4f(uColorsDepthLoc, p.waterDepth, relFlowMag, if (p.guideEnabled) 1f else 0f, absCurRad)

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

    GLES20.glUniform4f(uV1Loc, (p.vAngle * (PI / 180.0)).toFloat(), p.vMaxWidth, p.vSatDist, p.vThickness)
    GLES20.glUniform4f(uV2Loc, p.vDecay, p.vNoise, p.vIntensity, p.propWidth)
    GLES20.glUniform4f(uPropBowLoc, p.propIntensity, p.propNoise, p.propDecay, p.bowWidth)
    GLES20.glUniform4f(uBowSideLoc, p.bowNoise, p.bowIntensity, p.sideWidth, p.sideNoise)
    GLES20.glUniform1f(uSideIntensityLoc, p.sideIntensity)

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

      uniform vec4  uV1;
      uniform vec4  uV2;
      uniform vec4  uPropBow;
      uniform vec4  uBowSide;
      uniform float uSideIntensity;

      const mat2 ROT_1 = mat2( 0.84147, -0.54030,  0.54030,  0.84147);
      const mat2 ROT_2 = mat2( 0.58168,  0.81342, -0.81342,  0.58168);
      const mat2 ROT_3 = mat2(-0.73737,  0.67549, -0.67549, -0.73737);
      const mat2 ROT_4 = mat2( 0.36236, -0.93204,  0.93204,  0.36236);
      const mat2 ROT_5 = mat2(-0.91113, -0.41212,  0.41212, -0.91113);

      float hash21(vec2 p) {
        p = fract(p * vec2(123.34, 456.21));
        p += dot(p, p + 45.32);
        return fract(p.x * p.y);
      }

      float vnoise(vec2 p) {
        vec2 i = floor(p);
        vec2 f = fract(p);
        vec2 u = f * f * (3.0 - 2.0 * f);
        float a = hash21(i);
        float b = hash21(i + vec2(1.0, 0.0));
        float c = hash21(i + vec2(0.0, 1.0));
        float d = hash21(i + vec2(1.0, 1.0));
        return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
      }

      vec3 vnoiseGrad(vec2 p) {
        vec2 i = floor(p);
        vec2 f = fract(p);
        vec2 u = f * f * (3.0 - 2.0 * f);
        vec2 du = 6.0 * f * (1.0 - f);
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
        float r = 1.0 - abs(n * 2.0 - 1.0);
        return r * r * r;
      }

      float hullHalfWidthAt(float y, float halfL, float halfW) {
        float u = clamp(y / max(0.005, halfL), -1.0, 1.0);
        if (u >= 0.0) {
          return halfW * pow(max(0.0, 1.0 - u), 0.56);
        }
        return halfW * (0.64 + 0.36 * smoothstep(-1.0, -0.18, u));
      }

      vec2 macroVariation(vec2 p, float t) {
        float m1 = vnoise(ROT_1 * (p * 0.092) + vec2(t * 0.025, -t * 0.018));
        float m2 = vnoise(ROT_3 * (p * 0.21)  + vec2(-t * 0.032, t * 0.021));
        return vec2(smoothstep(0.18, 0.85, m1 * 0.65 + m2 * 0.35),
                    smoothstep(0.22, 0.82, m2 * 0.60 + m1 * 0.40));
      }

      float oceanHeight(vec2 p, float t, float windEnergy) {
        float fine = max(0.25, uWave.y);
        float ripAmt = uWave.z;
        vec2 sp = p * fine;

        vec2 warp = vec2(
          vnoise(ROT_2 * (sp * 0.34) + vec2(t * 0.09, -t * 0.06)),
          vnoise(ROT_4 * (sp * 0.37) + vec2(-t * 0.07, t * 0.11))
        ) - 0.5;
        vec2 wp = sp + warp * 0.52;

        vec2 p1 = ROT_1 * wp; p1.x *= 0.56; p1.y *= 1.38;
        float w1 = ridgeNoise(p1 * 0.66 + vec2(0.0, t * 0.28));

        vec2 p2 = ROT_2 * wp; p2.x *= 0.64; p2.y *= 1.24;
        float w2 = ridgeNoise(p2 * 1.11 + vec2(-t * 0.21, t * 0.34));

        vec2 p3 = ROT_3 * wp; p3.x *= 0.78;
        float w3 = ridgeNoise(p3 * 2.17 + vec2(t * 0.48, -t * 0.26));

        vec2 p4 = ROT_4 * sp;
        float w4 = ridgeNoise(p4 * 3.83 + vec2(-t * 0.62, -t * 0.41));

        vec2 p5 = ROT_5 * sp;
        float w5 = vnoise(p5 * 7.20 + vec2(t * 0.86, t * 0.54));

        float swellH = (w1 * 0.62 + w2 * 0.38) * (0.58 * uWave.x);
        float chopH  = (w3 * 0.60 + w4 * 0.40) * (0.28 * mix(0.75, 1.18, windEnergy) * mix(0.35, 1.0, clamp(uWave.x, 0.0, 1.5)));
        float ripH   = w5 * (0.14 * ripAmt * mix(0.80, 1.20, windEnergy));
        return swellH + chopH + ripH;
      }

      vec2 microCapillarySlope(vec2 p, float t) {
        float fine = max(0.25, uWave.y);
        vec3 g1 = vnoiseGrad(ROT_3 * (p * fine * 11.8) + vec2(t * 1.05, -t * 0.72));
        vec3 g2 = vnoiseGrad(ROT_5 * (p * fine * 22.9) + vec2(-t * 1.42, t * 0.94));
        return (-(g1.yz * ROT_3) * 0.062 - (g2.yz * ROT_5) * 0.038) * uWave.z;
      }

      float computeLacePattern(vec2 p, float t) {
        vec2 f1 = ROT_2 * (p * 5.2)  + vec2(t * 0.28, -t * 0.21);
        vec2 f2 = ROT_4 * (p * 12.1) + vec2(-t * 0.44, t * 0.37);
        vec2 f3 = ROT_1 * (p * 24.8) + vec2(t * 0.56,  t * 0.42);
        float webA = 1.0 - abs(vnoise(f1) * 2.0 - 1.0);
        float webB = 1.0 - abs(vnoise(f2) * 2.0 - 1.0);
        float bubbles = vnoise(f3);
        float m = webA * 0.56 + webB * 0.44;
        float lace = m * m;
        lace = lace * lace;
        return smoothstep(0.20, 0.68, lace * (0.72 + 0.56 * bubbles));
      }

      float wakeFoamTex(vec2 q) {
        float n1 = vnoise(ROT_1 * q);
        float web1 = 1.0 - abs(vnoise(ROT_3 * (q * 2.15) + n1 * 0.55) * 2.0 - 1.0);
        float web2 = 1.0 - abs(vnoise(ROT_4 * (q * 4.65) - n1 * 0.35) * 2.0 - 1.0);
        float specks = vnoise(ROT_5 * (q * 9.20));
        float lace = web1 * 0.50 + web2 * 0.34 + specks * 0.16;
        return clamp(lace * lace * 1.38 + specks * 0.22, 0.0, 1.0);
      }

      float wakeWaveHeight(vec2 sc, vec2 adv, float vDrive, float propDrive, float bowDrive, float streakStretch) {
        float halfL = max(0.01, uShip.x * 0.5);
        float halfW = max(0.004, uShip.y * 0.5);
        float absX = abs(sc.x);
        float sBow = halfL - sc.y;
        float sStern = -halfL - sc.y;
        float h = 0.0;

        float vInt = uV2.z;
        if (vInt > 0.001 && vDrive > 0.001 && sBow > -0.04) {
          float tanA = tan(clamp(uV1.x, 0.05, 0.96));
          float maxW = max(0.02, uV1.y);
          float satD = max(0.04, uV1.z);
          float thick = max(0.004, uV1.w);
          float decayD = max(0.06, uV2.x);

          float pS = max(0.0, sBow);
          float armOffset = mix(pS * tanA, maxW * (1.0 - exp(-pS / satD)), smoothstep(0.0, satD, pS));
          float armX = halfW * 0.34 + min(armOffset, maxW);
          float dSigned = absX - armX;
          float effThick = thick * (0.46 + 0.55 * smoothstep(0.0, 0.42, pS));
          float fade = exp(-pS / decayD) * smoothstep(-0.015, 0.028, sBow);

          float crest = exp(-(dSigned * dSigned) / max(0.000018, effThick * effThick * 0.42));
          float trough = exp(-((dSigned + effThick * 0.85) * (dSigned + effThick * 0.85)) / max(0.000024, effThick * effThick * 0.72));
          float echelonEnv = exp(-max(0.0, absX - armX) * 18.0) * step(absX, armX + effThick * 1.4);
          float feather = sin((sBow - absX * 0.82 - adv.x) * 46.0);
          float cusps = sin((sBow - adv.x) * 34.0 + absX * 14.0) * 0.16 * smoothstep(armX * 1.02, armX * 0.25, absX);

          h += ((crest * 0.62 - trough * 0.34) * (0.76 + 0.24 * feather) + cusps * echelonEnv) * fade * vInt * vDrive * 0.020;

          float d2 = absX - armX * 0.72;
          float crest2 = exp(-(d2 * d2) / max(0.000015, effThick * effThick * 0.30));
          h += crest2 * fade * vInt * vDrive * 0.0075;
        }

        float propInt = uPropBow.x;
        if (propInt > 0.001 && propDrive > 0.001 && sStern > -0.04) {
          float pBaseW = max(0.004, uV2.w);
          float pDecayD = max(0.05, uPropBow.z);
          float pS = max(0.0, sStern);
          float pSpread = pBaseW * (0.78 + 0.86 * sqrt(pS + 0.012));
          float pEnv = exp(-(sc.x * sc.x) / max(0.00003, pSpread * pSpread)) * exp(-pS / pDecayD) * smoothstep(-0.025, 0.02, sStern);
          float qY = (sStern - adv.x * 1.32) / streakStretch;
          float qX = sc.x - adv.y;
          float chop = (vnoise(vec2(qX * 92.0, qY * 32.0)) - 0.5) * 1.2 + (vnoise(vec2(qX * 165.0, qY * 68.0)) - 0.5) * 0.6;
          h += (-0.28 + chop * 0.95) * pEnv * propInt * propDrive * 0.010;
        }

        float bowInt = uBowSide.y;
        if (bowInt > 0.001 && bowDrive > 0.001 && abs(sc.y - halfL) < 0.22) {
          float bW = max(0.006, uPropBow.w);
          float bowCurveY = halfL - (sc.x * sc.x) / max(0.008, bW * 1.12);
          float dBow = sc.y - bowCurveY;
          float bowCrest = exp(-(dBow * dBow) / max(0.000018, (bW * 0.34) * (bW * 0.34)));
          float bowTrough = exp(-((dBow - bW * 0.44) * (dBow - bW * 0.44)) / max(0.000024, (bW * 0.45) * (bW * 0.45)));
          float bowLat = exp(-(sc.x * sc.x) / max(0.00006, (bW * 1.55) * (bW * 1.55)));
          h += (bowCrest * 0.85 - bowTrough * 0.30) * bowLat * bowInt * bowDrive * 0.018;
        }

        return h;
      }

      vec3 computeShipWakes(vec2 sc, vec2 adv, float vDrive, float propDrive, float bowDrive, float streakStretch, float waveCrestMod) {
        float halfL = max(0.01, uShip.x * 0.5);
        float halfW = max(0.004, uShip.y * 0.5);
        float x = sc.x;
        float y = sc.y;
        float absX = abs(x);
        float sBow = halfL - y;
        float sStern = -halfL - y;

        float foamOut = 0.0;
        float subOut = 0.0;
        float ridgeOut = 0.0;

        float hullHW = hullHalfWidthAt(y, halfL, halfW);
        float insideHull = (abs(y) <= halfL && absX <= hullHW) ? 1.0 : 0.0;

        // 1. V-Wake
        float vInt = uV2.z;
        if (vInt > 0.001 && vDrive > 0.001 && sBow > -0.03) {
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
          float armX = halfW * 0.34 + min(armOffset, maxW);

          float dSigned = absX - armX;
          float effThick = thick * (0.46 + 0.55 * smoothstep(0.0, 0.42, pS));
          float armWidth = (dSigned > 0.0) ? (effThick * 0.50) : (effThick * 1.02);
          float armCore = exp(-(dSigned * dSigned) / max(0.000016, armWidth * armWidth));

          float feather = 0.5 + 0.5 * sin((sBow - absX * 0.82 - adv.x) * 46.0);
          float armFade = exp(-pS / decayD) * smoothstep(-0.012, 0.028, sBow);

          vec2 vQ = vec2((x - adv.y) * 26.0, (sBow - adv.x) * 24.0 / (0.85 + 0.15 * streakStretch));
          float vTex = wakeFoamTex(vQ);
          float vLace = smoothstep(0.38, 0.80, vTex);
          float vNoiseMod = mix(smoothstep(0.18, 0.70, vTex), vLace, vNoiseAmt);

          float vWave = armCore * armFade * (0.58 + 0.42 * feather * feather) * (1.0 - insideHull * 0.85);
          subOut += vWave * vInt * vDrive * 0.24;
          foamOut += vWave * vNoiseMod * waveCrestMod * vInt * vDrive * 0.88;
          ridgeOut = max(ridgeOut, vWave * vInt * vDrive);

          float dArm2 = abs(absX - armX * 0.72);
          float arm2 = exp(-(dArm2 * dArm2) / max(0.000014, (effThick * 0.52) * (effThick * 0.52))) * armFade * (1.0 - insideHull * 0.90);
          foamOut += arm2 * smoothstep(0.46, 0.84, vTex) * waveCrestMod * vInt * vDrive * 0.40;
        }

        // 2. Center Prop Wash
        float propInt = uPropBow.x;
        if (propInt > 0.001 && propDrive > 0.001 && sStern > -0.04) {
          float pBaseW = max(0.004, uV2.w);
          float pNoiseAmt = uPropBow.y;
          float pDecayD = max(0.05, uPropBow.z);

          float pS = max(0.0, sStern);
          float pSpread = pBaseW * (0.78 + 0.86 * sqrt(pS + 0.012));
          float distRatio = clamp(pS / max(0.18, pDecayD * 0.58), 0.0, 1.0);

          float meander = (vnoise(vec2(1.9, (sStern - adv.x) * 4.2)) - 0.5) * pSpread * 0.46 * smoothstep(0.0, 0.22, pS);
          float px = x - meander;
          float absPx = abs(px);

          float pCore = exp(-(px * px) / max(0.00003, pSpread * pSpread));
          float edgeDist = abs(absPx - pSpread * 0.76);
          float shearEdges = exp(-(edgeDist * edgeDist) / max(0.000016, (pSpread * 0.25) * (pSpread * 0.25)));
          float pFade = exp(-pS / pDecayD) * smoothstep(-0.025, 0.02, sStern);

          float qWaterY = (sStern - adv.x) / streakStretch;
          float qChurnY = (sStern - adv.x * 1.48) / streakStretch;
          float qWaterX = px - adv.y;

          float streakFine = vnoise(vec2(qWaterX * 145.0, qWaterY * 14.0));
          float streakMid  = vnoise(vec2(qWaterX * 66.0,  qWaterY * 7.2));
          float cellWeb    = 1.0 - abs(vnoise(ROT_3 * vec2(qWaterX * 42.0, qChurnY * 24.0)) * 2.0 - 1.0);
          float microSpeck = vnoise(vec2(qWaterX * 215.0, qChurnY * 46.0));

          float nearChurn  = smoothstep(0.20, 0.66, cellWeb * 0.46 + streakMid * 0.32 + microSpeck * 0.28);
          float farStreaks = smoothstep(0.45, 0.80, streakFine * 0.50 + streakMid * 0.26 + (cellWeb * cellWeb) * 0.38);
          float jetTex = mix(nearChurn, farStreaks, smoothstep(0.06, 0.62, distRatio));
          float pNoiseMod = mix(smoothstep(0.18, 0.68, cellWeb * 0.72 + streakFine * 0.28), jetTex, pNoiseAmt);

          float propEnv = (pCore * mix(0.95, 0.68, distRatio) + shearEdges * 0.38) * pFade * propDrive * propInt;
          subOut += propEnv * mix(0.58, 0.22, distRatio) * (0.62 + 0.38 * streakMid);
          foamOut += propEnv * pNoiseMod * mix(0.88, 1.0, waveCrestMod) * 1.02;
          ridgeOut = max(ridgeOut, propEnv * 0.75);
        }

        // 3. Bow Spray
        float bowInt = uBowSide.y;
        if (bowInt > 0.001 && bowDrive > 0.001 && abs(y - halfL) < 0.24) {
          float bW = max(0.006, uPropBow.w);
          float bNoiseAmt = uBowSide.x;

          float sweepBack = 1.0 + clamp((streakStretch - 1.0) * 0.45, 0.0, 0.75);
          float bowCurveY = halfL - (x * x) * sweepBack / max(0.008, bW * 1.08);
          float dBow = y - bowCurveY;
          float bowTrailW = (dBow < 0.0) ? (bW * 0.44 * streakStretch) : (bW * 0.24);
          float bowBand = exp(-(dBow * dBow) / max(0.000018, bowTrailW * bowTrailW));
          float bowLat = exp(-(x * x) / max(0.00006, (bW * 1.62) * (bW * 1.62)));
          float bowFrontTrim = smoothstep(-0.045 * streakStretch, 0.006, dBow + bW * 0.48);

          vec2 bQ = vec2((x - adv.y) * 34.0, (sBow - adv.x * 1.08) * 30.0 / streakStretch);
          float bTex = wakeFoamTex(bQ);
          float bSpeck = vnoise(vec2(bQ.x * 2.8, bQ.y * 2.2));
          float bLace = smoothstep(0.32, 0.76, bTex * 0.78 + bSpeck * 0.28);
          float bNoiseMod = mix(smoothstep(0.16, 0.64, bTex), bLace, bNoiseAmt);

          float bowMask = bowBand * bowLat * bowFrontTrim * bowDrive * bowInt;
          subOut += bowMask * 0.34;
          foamOut += bowMask * bNoiseMod * (0.72 + 0.38 * waveCrestMod) * 1.08;
          ridgeOut = max(ridgeOut, bowMask * 0.9);
        }

        // 4. Hull Side Foam
        if (uSideIntensity > 0.001 && bowDrive > 0.001 && abs(y) <= halfL + 0.045 * streakStretch) {
          float sW = max(0.003, uBowSide.z);
          float sNoiseAmt = uBowSide.w;

          float aftBuild = smoothstep(halfL, -halfL, y);
          float effSW = sW * (0.72 + 0.58 * aftBuild);
          float dSide = abs(absX - hullHW);
          float sideBand = exp(-(dSide * dSide) / max(0.000012, effSW * effSW));
          float lenMask = smoothstep(-halfL - 0.032 * streakStretch, -halfL + 0.018, y) * smoothstep(halfL + 0.018, halfL - 0.012, y);
          float outBias = mix(0.16, 1.0, smoothstep(-0.004, 0.005, absX - hullHW));

          vec2 sQ = vec2((x - adv.y) * 58.0, (sBow - adv.x * 1.04) * 32.0 / streakStretch);
          float sTex = wakeFoamTex(sQ);
          float sStreak = vnoise(vec2(sQ.x * 2.1, sQ.y * 0.65));
          float sLace = smoothstep(0.38, 0.80, sTex * 0.68 + sStreak * 0.42);
          float sNoiseMod = mix(smoothstep(0.18, 0.66, sTex), sLace, sNoiseAmt);

          float sideMask = sideBand * lenMask * outBias * bowDrive * uSideIntensity;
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
        vec2 centered = (gl_FragCoord.xy - 0.5 * res) / minDim;

        float hRad = uShip.z;
        vec2 shipFwd   = vec2(sin(hRad), cos(hRad));
        vec2 shipRight = vec2(cos(hRad), -sin(hRad));
        vec2 shipCoord = vec2(dot(centered, shipRight), dot(centered, shipFwd));

        vec2 worldPos = (centered + uScrolls.xy) * scale;
        vec2 macro = macroVariation(worldPos, t);
        float macroTint = macro.x;
        float windEnergy = macro.y;

        vec2 wakeAdv = uScrolls.zw;
        float relFlow = uColorsDepth.y;
        float vDrive    = smoothstep(0.02, 0.38, relFlow) * clamp(0.24 + relFlow * 0.88, 0.0, 1.48);
        float bowDrive  = smoothstep(0.015, 0.34, relFlow) * clamp(0.26 + relFlow * 0.92, 0.0, 1.55);
        float propDrive = smoothstep(0.01, 0.26, max(uShip.w, relFlow * 0.32)) * clamp(0.30 + uShip.w * 0.86, 0.0, 1.52);
        float streakStretch = 1.0 + clamp(relFlow * 0.68, 0.0, 2.1);

        float eps = clamp(0.018 * (scale / 14.0), 0.012, 0.055);
        float h  = oceanHeight(worldPos, t, windEnergy);
        float hx = oceanHeight(worldPos + vec2(eps, 0.0), t, windEnergy);
        float hy = oceanHeight(worldPos + vec2(0.0, eps), t, windEnergy);
        vec2 oceanSlope = vec2(h - hx, h - hy) / eps;

        float wEps = 0.0042;
        float wh  = wakeWaveHeight(shipCoord, wakeAdv, vDrive, propDrive, bowDrive, streakStretch);
        float whx = wakeWaveHeight(shipCoord + vec2(wEps, 0.0), wakeAdv, vDrive, propDrive, bowDrive, streakStretch);
        float why = wakeWaveHeight(shipCoord + vec2(0.0, wEps), wakeAdv, vDrive, propDrive, bowDrive, streakStretch);
        vec2 wakeSlopeLocal = vec2(wh - whx, wh - why) / wEps;
        vec2 wakeSlopeWorld = (shipRight * wakeSlopeLocal.x + shipFwd * wakeSlopeLocal.y) * 1.45;

        vec2 microSlope = microCapillarySlope(worldPos, t);
        float reliefScale = mix(0.29, 0.44, windEnergy);
        vec3 N = normalize(vec3((oceanSlope + microSlope) * reliefScale + wakeSlopeWorld, 1.0));

        vec3 V = vec3(0.0, 0.0, 1.0);
        vec3 L = normalize(uSunDir);
        vec3 H = normalize(L + V);

        float NdotL = max(dot(N, L), 0.0);
        float NdotV = max(dot(N, V), 0.0);
        float slopeMag = length(oceanSlope);

        float denom = max(0.32, uWave.x * 0.65 + uWave.z * 0.25 + 0.12);
        float heightNorm = clamp((h + wh * 16.0) / denom, 0.0, 1.28);

        float waveCrestMod = mix(0.36, 1.24, smoothstep(0.10, 0.84, heightNorm + slopeMag * 0.24));

        vec3 wake = computeShipWakes(shipCoord, wakeAdv, vDrive, propDrive, bowDrive, streakStretch, waveCrestMod);
        float wakeFoam = wake.x;
        float wakeSub  = wake.y;
        float wakeRidge = wake.z;

        float depth = max(0.05, uColorsDepth.x);
        float shallowVis = exp(-depth * 0.36);
        float seabedPattern = 0.72 + 0.28 * vnoise(ROT_2 * (worldPos * 0.45));
        vec3 seabedCol = uSeabedColor * seabedPattern;

        vec3 deepBase = mix(uDeepColor * 0.85, uDeepColor * 1.16, macroTint);
        vec3 shallowBase = mix(uShallowColor * 0.86, uShallowColor * 1.15, 1.0 - macroTint * 0.45);
        vec3 bodyCol = mix(deepBase, shallowBase, clamp(shallowVis * 0.72 + smoothstep(0.42, 0.94, heightNorm) * 0.65, 0.0, 1.0));
        bodyCol = mix(bodyCol, seabedCol, clamp(shallowVis * 0.42 * (1.0 - smoothstep(0.25, 0.90, heightNorm)), 0.0, 0.55));

        vec3 aeratedCol = mix(uShallowColor * 1.15, mix(uShallowColor, uSunColor, 0.38), 0.48);
        bodyCol = mix(bodyCol, aeratedCol, wakeSub * 0.72);

        float sunElevFactor = clamp(L.z, 0.10, 1.0);
        float shadowMask = smoothstep(0.06, 0.92, NdotL);
        float lighting = mix(mix(0.26, 0.52, sunElevFactor), 1.22, shadowMask);
        float troughAO = mix(0.68, 1.06, smoothstep(0.08, 0.66, heightNorm));
        vec3 col = bodyCol * lighting * troughAO * mix(vec3(0.80, 0.88, 0.98), uSunColor, 0.46);

        vec3 sssDir = normalize(L - N * 0.62);
        float sss = pow(max(dot(V, -sssDir), 0.0), 3.0);
        col += mix(uShallowColor, uSunColor, 0.22) * sss * (smoothstep(0.38, 0.90, heightNorm) * 0.28 + wakeRidge * 0.14);

        vec3 skyCol = mix(vec3(0.24, 0.48, 0.72), uSunColor * 0.66 + vec3(0.16, 0.22, 0.30), 0.40);
        float fresnel = 0.025 + 0.975 * pow(1.0 - NdotV, 4.2);
        col = mix(col, skyCol, clamp(fresnel * 0.66, 0.0, 0.60));

        float NdotH = max(dot(N, H), 0.0);
        float glint = (pow(NdotH, 24.0) * 0.22 + pow(NdotH, 220.0) * 1.65) * mix(1.42, 0.86, sunElevFactor);
        col += uSunColor * glint * (0.72 + 0.48 * smoothstep(0.18, 0.85, heightNorm) + wakeRidge * 0.42);

        float globalFoam = 0.0;
        if (uWave.w > 0.001) {
          float crestZone = smoothstep(0.46, 0.80, heightNorm + slopeMag * 0.14 + (windEnergy - 0.5) * 0.10);
          float lace = computeLacePattern(worldPos * max(0.35, uWave.y * 0.9), t);
          globalFoam = clamp(crestZone * lace * uWave.w, 0.0, 1.0);
        }

        float totalFoam = clamp(globalFoam + wakeFoam, 0.0, 1.0);
        if (totalFoam > 0.001) {
          vec3 foamDeepTint = mix(uDeepColor * 1.35 + vec3(0.14, 0.24, 0.30), uShallowColor * 0.92, 0.55);
          vec3 foamShadow = mix(foamDeepTint, uSunColor * 0.55, 0.22);
          vec3 foamSunlit = mix(vec3(0.92, 0.97, 0.99), uSunColor, 0.36);
          float foamLit = smoothstep(0.10, 0.88, NdotL) * mix(0.62, 1.08, smoothstep(0.08, 0.80, heightNorm));
          vec3 foamCol = mix(foamShadow, foamSunlit, clamp(foamLit, 0.0, 1.0));
          foamCol += uSunColor * pow(NdotH, 36.0) * 0.35 * wakeFoam;
          col = mix(col, foamCol, totalFoam * 0.84);
        }

        float halfL = max(0.01, uShip.x * 0.5);
        float halfW = max(0.004, uShip.y * 0.5);
        float hHW = hullHalfWidthAt(shipCoord.y, halfL, halfW);
        if (abs(shipCoord.y) < halfL + 0.02 && abs(shipCoord.x) < hHW + 0.03) {
          float dHullX = max(0.0, abs(shipCoord.x) - hHW);
          float dHullY = max(0.0, abs(shipCoord.y) - halfL);
          float dHull = length(vec2(dHullX, dHullY));
          float shadow = exp(-(dHull * dHull) / 0.00028);
          col *= 1.0 - shadow * 0.22;
        }

        col = (col * (2.51 * col + 0.03)) / (col * (2.43 * col + 0.59) + 0.14);
        col *= 1.0 - smoothstep(0.54, 0.94, length(vUv - 0.5)) * 0.06;

        col = applyHullGuide(col, shipCoord, 1.0 / minDim);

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
