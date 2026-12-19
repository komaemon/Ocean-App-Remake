package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay
import kotlin.math.min

private val OceanDeepBg = Color(0xFF031326)
private const val IDLE_AUTO_HIDE_MS = 5000L

class MainActivity : ComponentActivity() {
  private val panelTriggerCount = mutableLongStateOf(0L)
  private val activityPulseMs = mutableLongStateOf(0L)
  private var lastCloseMs = 0L
  private var isImmersive = true
  private var isShipDragging = false

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    applySystemBars(true)

    setContent {
      MyApplicationTheme(darkTheme = true, dynamicColor = false) {
        var fullscreenState by remember { mutableStateOf(true) }
        OceanDisplayScreen(
          externalRevealSignal = panelTriggerCount.longValue,
          externalActivityMs = activityPulseMs.longValue,
          isFullscreen = fullscreenState,
          onToggleFullscreen = {
            fullscreenState = !fullscreenState
            isImmersive = fullscreenState
            applySystemBars(fullscreenState)
          },
          onPanelExplicitlyClosed = { lastCloseMs = SystemClock.uptimeMillis() },
          onShipDraggingChange = { isShipDragging = it }
        )
      }
    }
  }

  override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
    when (ev.actionMasked) {
      MotionEvent.ACTION_HOVER_MOVE,
      MotionEvent.ACTION_HOVER_ENTER,
      MotionEvent.ACTION_SCROLL,
      MotionEvent.ACTION_MOVE -> {
        val now = SystemClock.uptimeMillis()
        if (now - lastCloseMs > 350L) {
          activityPulseMs.longValue = now
          panelTriggerCount.longValue = now
        }
      }
    }
    return super.dispatchGenericMotionEvent(ev)
  }

  override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
    val now = SystemClock.uptimeMillis()
    when (ev.actionMasked) {
      MotionEvent.ACTION_MOVE -> {
        if (!isShipDragging && now - lastCloseMs > 350L) {
          activityPulseMs.longValue = now
        }
      }
      MotionEvent.ACTION_DOWN -> activityPulseMs.longValue = now
    }
    return super.dispatchTouchEvent(ev)
  }

  override fun onWindowFocusChanged(hasFocus: Boolean) {
    super.onWindowFocusChanged(hasFocus)
    if (hasFocus && isImmersive) applySystemBars(true)
  }

  private fun applySystemBars(fullscreen: Boolean) {
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    if (fullscreen) {
      controller.systemBarsBehavior =
        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      controller.hide(WindowInsetsCompat.Type.systemBars())
    } else {
      controller.show(WindowInsetsCompat.Type.systemBars())
    }
  }
}

@Composable
fun OceanDisplayScreen(
  externalRevealSignal: Long,
  externalActivityMs: Long,
  isFullscreen: Boolean,
  onToggleFullscreen: () -> Unit,
  onPanelExplicitlyClosed: () -> Unit,
  onShipDraggingChange: (Boolean) -> Unit
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  var params by remember { mutableStateOf(OceanPrefs.load(context)) }
  val latestParams = rememberUpdatedState(params)
  var activePresetKey by remember { mutableStateOf("deepOcean") }
  var historyEntries by remember { mutableStateOf(OceanPrefs.loadHistory(context)) }
  var selectedHistoryId by remember { mutableStateOf<String?>(null) }
  var panelVisible by remember { mutableStateOf(false) }
  var showHint by remember { mutableStateOf(true) }
  var toastMessage by remember { mutableStateOf<String?>(null) }
  var lastActivityMs by remember { mutableLongStateOf(0L) }
  var idleProgress by remember { mutableFloatStateOf(1f) }

  fun revealAndRefresh() {
    lastActivityMs = SystemClock.uptimeMillis()
    idleProgress = 1f
    panelVisible = true
    showHint = false
  }

  fun refreshIfVisible() {
    if (panelVisible) {
      lastActivityMs = SystemClock.uptimeMillis()
      idleProgress = 1f
    }
  }

  LaunchedEffect(externalRevealSignal) { if (externalRevealSignal > 0L) revealAndRefresh() }
  LaunchedEffect(externalActivityMs) { if (externalActivityMs > 0L) refreshIfVisible() }
  LaunchedEffect(toastMessage) {
    if (toastMessage != null) {
      delay(2000L)
      toastMessage = null
    }
  }

  val glView = remember(context) {
    OceanGLSurfaceView(context).apply {
      renderer.params = params
      setOnHoverListener { _, ev ->
        if (ev.actionMasked == MotionEvent.ACTION_HOVER_MOVE || ev.actionMasked == MotionEvent.ACTION_HOVER_ENTER) {
          revealAndRefresh()
        }
        false
      }
      setOnGenericMotionListener { _, ev ->
        if (ev.actionMasked == MotionEvent.ACTION_HOVER_MOVE ||
          ev.actionMasked == MotionEvent.ACTION_HOVER_ENTER ||
          ev.actionMasked == MotionEvent.ACTION_SCROLL
        ) {
          revealAndRefresh()
        }
        false
      }
    }
  }

  LaunchedEffect(params) {
    glView.renderer.params = params
    OceanPrefs.save(context, params)
  }

  LaunchedEffect(Unit) {
    delay(3200L)
    showHint = false
  }

  LaunchedEffect(panelVisible, lastActivityMs) {
    if (!panelVisible) {
      idleProgress = 1f
      return@LaunchedEffect
    }
    while (true) {
      val elapsed = SystemClock.uptimeMillis() - lastActivityMs
      if (elapsed >= IDLE_AUTO_HIDE_MS) {
        idleProgress = 0f
        panelVisible = false
        break
      }
      idleProgress = 1f - (elapsed.toFloat() / IDLE_AUTO_HIDE_MS.toFloat())
      delay(40L)
    }
  }

  DisposableEffect(lifecycleOwner, glView) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> glView.onResume()
        Lifecycle.Event.ON_PAUSE -> glView.onPause()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      glView.onPause()
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(OceanDeepBg)
      .pointerInput(Unit) {
        awaitPointerEventScope {
          while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            when (event.type) {
              PointerEventType.Enter -> revealAndRefresh()
              PointerEventType.Move -> {
                if (event.changes.none { it.pressed }) {
                  revealAndRefresh()
                }
              }
              PointerEventType.Press, PointerEventType.Scroll -> refreshIfVisible()
              else -> Unit
            }
          }
        }
      }
      .testTag("ocean_surface_root")
  ) {
    AndroidView(
      factory = { glView },
      modifier = Modifier
        .fillMaxSize()
        .pointerInput(Unit) {
          detectTapGestures(
            onTap = { if (!panelVisible) revealAndRefresh() else refreshIfVisible() },
            onDoubleTap = {
              if (panelVisible) {
                onPanelExplicitlyClosed()
                panelVisible = false
              } else {
                revealAndRefresh()
              }
            }
          )
        }
        .pointerInput(Unit) {
          detectDragGestures(
            onDragStart = {
              onShipDraggingChange(true)
              refreshIfVisible()
            },
            onDragEnd = {
              onShipDraggingChange(false)
              OceanPrefs.save(context, latestParams.value)
              refreshIfVisible()
            },
            onDragCancel = {
              onShipDraggingChange(false)
              OceanPrefs.save(context, latestParams.value)
            },
            onDrag = { change, dragAmount ->
              change.consume()
              val minDim = min(size.width, size.height).coerceAtLeast(1).toFloat()
              val cur = latestParams.value
              val updated = cur.copy(
                shipOffsetX = (cur.shipOffsetX + dragAmount.x / minDim).coerceIn(-1.5f, 1.5f),
                shipOffsetY = (cur.shipOffsetY - dragAmount.y / minDim).coerceIn(-1.5f, 1.5f)
              )
              glView.renderer.params = updated
              params = updated
              refreshIfVisible()
            }
          )
        }
        .testTag("ocean_gl_canvas")
    )

    AnimatedVisibility(
      visible = showHint && !panelVisible,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(bottom = 24.dp, start = 16.dp, end = 16.dp)
    ) {
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color(0x9E04101E),
        border = BorderStroke(1.dp, Color(0x36B2E2F8))
      ) {
        Text(
          text = "マウス移動 / ダブルタップで設定表示（5秒無操作で自動非表示）",
          color = Color(0xEAE4F4FE),
          fontSize = 12.sp,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )
      }
    }

    AnimatedVisibility(
      visible = toastMessage != null,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier
        .align(Alignment.TopCenter)
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(top = 18.dp)
    ) {
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color(0xEA0E3042),
        border = BorderStroke(1.dp, Color(0x884ECBE0))
      ) {
        Text(
          text = toastMessage.orEmpty(),
          color = Color(0xFFEEFAFF),
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
      }
    }

    AnimatedVisibility(
      visible = panelVisible,
      enter = fadeIn() + slideInHorizontally { it / 5 } + scaleIn(initialScale = 0.97f),
      exit = fadeOut() + slideOutHorizontally { it / 5 } + scaleOut(targetScale = 0.97f),
      modifier = Modifier
        .align(Alignment.CenterEnd)
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(12.dp)
    ) {
      OceanSettingsPanel(
        params = params,
        activePresetKey = activePresetKey,
        historyEntries = historyEntries,
        selectedHistoryId = selectedHistoryId,
        idleProgress = idleProgress,
        isFullscreen = isFullscreen,
        onParamsChange = { updated ->
          glView.renderer.params = updated
          params = updated
        },
        onApplyPreset = { preset ->
          activePresetKey = preset.key
          val updated = preset.params.copy(
            guideEnabled = params.guideEnabled,
            shipOffsetX = params.shipOffsetX,
            shipOffsetY = params.shipOffsetY
          )
          glView.renderer.params = updated
          params = updated
          toastMessage = "プリセット適用: ${preset.label}"
        },
        onApplyHistory = { entry, slot ->
          activePresetKey = entry.presetKey
          selectedHistoryId = entry.id
          glView.renderer.params = entry.params
          params = entry.params
          OceanPrefs.save(context, entry.params)
          toastMessage = "履歴 #$slot を適用しました"
        },
        onOverwriteHistory = { targetId ->
          val now = System.currentTimeMillis()
          val updatedList = historyEntries.map { entry ->
            if (entry.id == targetId) {
              entry.copy(savedAt = now, presetKey = activePresetKey, params = params)
            } else {
              entry
            }
          }
          historyEntries = updatedList
          OceanPrefs.saveHistory(context, updatedList)
          OceanPrefs.save(context, params)
          toastMessage = "選択中の履歴を上書き保存しました"
        },
        onDeleteHistory = { targetId ->
          val updatedList = historyEntries.filterNot { it.id == targetId }
          historyEntries = updatedList
          if (selectedHistoryId == targetId) selectedHistoryId = null
          OceanPrefs.saveHistory(context, updatedList)
          toastMessage = "履歴を削除しました"
        },
        onSave = {
          OceanPrefs.save(context, params)
          val now = System.currentTimeMillis()
          val newEntry = OceanHistoryEntry(
            id = "h_${now}_${(0..999).random()}",
            savedAt = now,
            presetKey = activePresetKey,
            params = params
          )
          val updatedList = (listOf(newEntry) + historyEntries).take(OceanPrefs.MAX_HISTORY)
          historyEntries = updatedList
          selectedHistoryId = newEntry.id
          OceanPrefs.saveHistory(context, updatedList)
          toastMessage = "現在の設定を保存しました（履歴 ${updatedList.size}/${OceanPrefs.MAX_HISTORY}）"
        },
        onReset = {
          activePresetKey = "deepOcean"
          selectedHistoryId = null
          val updated = OceanParams()
          glView.renderer.params = updated
          params = updated
          OceanPrefs.save(context, updated)
          toastMessage = "デフォルト設定に戻しました（履歴は保持）"
        },
        onCopyJson = {
          val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
          cb.setPrimaryClip(ClipData.newPlainText("Ocean Display Settings", OceanPrefs.toJson(params)))
          toastMessage = "設定JSONをコピーしました"
        },
        onResetShipPosition = {
          val updated = params.copy(shipOffsetX = 0f, shipOffsetY = 0f)
          glView.renderer.params = updated
          params = updated
          OceanPrefs.save(context, updated)
          toastMessage = "船の位置を中央に戻しました"
        },
        onToggleFullscreen = onToggleFullscreen,
        onClose = {
          onPanelExplicitlyClosed()
          panelVisible = false
        },
        onUserInteract = { refreshIfVisible() }
      )
    }
  }
}
