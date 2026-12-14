package dev.librezam.droid.recognition

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dev.librezam.core.visibleLinks
import dev.librezam.droid.LibrezamApp
import dev.librezam.droid.MainActivity
import dev.librezam.droid.R
import dev.librezam.droid.ui.withAppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Draws a movable recognition button over other apps. The window stays up for as
 * long as the user leaves the button enabled, so a tap can start listening without
 * opening Librezam.
 */
class FloatingButtonService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val controller by lazy { (application as LibrezamApp).recognition }
    private var overlay: Overlay? = null
    private var watchJob: Job? = null
    private var hideJob: Job? = null
    private var shownKey: String? = null
    private var foreground = false

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            FloatingButton.remember(this, enabled = false)
            stopSelf()
            return START_NOT_STICKY
        }
        if (!FloatingButton.isEnabled(this) || !Settings.canDrawOverlays(this)) {
            if (!enterForeground()) return START_NOT_STICKY
            stopSelf()
            return START_NOT_STICKY
        }
        if (!enterForeground()) return START_NOT_STICKY
        if (overlay == null) {
            val created = Overlay(::onTap)
            if (!created.attach()) {
                FloatingButton.remember(this, enabled = false)
                stopSelf()
                return START_NOT_STICKY
            }
            overlay = created
        }
        watch()
        return START_STICKY
    }

    override fun onDestroy() {
        hideJob?.cancel()
        watchJob?.cancel()
        scope.cancel()
        overlay?.detach()
        overlay = null
        if (foreground) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            foreground = false
        }
        super.onDestroy()
    }

    private fun watch() {
        if (watchJob?.isActive == true) return
        // StateFlow replays the last result. Turning the button back on should not
        // flash a card for a recognition that already finished.
        var skipFinishedResult = controller.phase.value.let { it is Phase.Match || it is Phase.Failed }
        watchJob = scope.launch {
            controller.phase.collect { phase ->
                if (skipFinishedResult) {
                    skipFinishedResult = false
                    if (phase is Phase.Match || phase is Phase.Failed) return@collect
                }
                render(phase)
            }
        }
    }

    private fun render(phase: Phase) {
        val key = when (phase) {
            is Phase.Listening -> "listen:${phase.backend}"
            is Phase.Match -> "match:${phase.track.timestamp}"
            is Phase.Failed -> "fail:${phase.reason}:${phase.detail}"
            Phase.Idle -> "idle"
        }
        if (key == shownKey) return
        shownKey = key
        hideJob?.cancel()
        val context = withAppLanguage()
        val bubble = overlay ?: return
        when (phase) {
            is Phase.Listening -> {
                bubble.showCard(
                    title = context.listeningStatus(phase),
                    subtitle = null,
                    link = null,
                    listening = true,
                )
            }
            is Phase.Match -> {
                // Opening a saved history entry is for the in-app screen.
                if (phase.fromHistory) {
                    bubble.hideCard()
                    return
                }
                val track = phase.track
                val link = visibleLinks(track, (application as LibrezamApp).store.data.value.selectedProviders)
                    .firstOrNull()
                bubble.showCard(
                    title = track.title.ifBlank { context.getString(R.string.app_name) },
                    subtitle = track.artist.takeIf { it.isNotBlank() },
                    link = link?.let { (provider, url) -> provider.name to url },
                    listening = false,
                )
                hideJob = scope.launch {
                    delay(CARD_VISIBLE_MS)
                    bubble.hideCard()
                }
            }
            is Phase.Failed -> {
                bubble.showCard(
                    title = context.recognitionFailure(phase.reason, phase.source),
                    subtitle = null,
                    link = null,
                    listening = false,
                )
                hideJob = scope.launch {
                    delay(CARD_VISIBLE_MS)
                    bubble.hideCard()
                }
            }
            Phase.Idle -> bubble.hideCard()
        }
    }

    private fun onTap() {
        if (controller.isRunning) {
            RecognitionService.cancel(this)
            return
        }
        val mic = android.Manifest.permission.RECORD_AUDIO
        if (ContextCompat.checkSelfPermission(this, mic) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            startActivity(MainActivity.intent(this, listen = true))
            return
        }
        try {
            RecognitionService.start(this)
        } catch (_: IllegalStateException) {
            startActivity(MainActivity.intent(this, listen = true))
        } catch (_: SecurityException) {
            startActivity(MainActivity.intent(this, listen = true))
        }
    }

    private fun enterForeground(): Boolean {
        val context = withAppLanguage()
        RecognitionNotifications.ensureChannels(context)
        return try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification(context),
                foregroundType(),
            )
            foreground = true
            true
        } catch (error: Exception) {
            if (!isStartBlocked(error)) throw error
            stopSelf()
            false
        }
    }

    private fun notification(context: android.content.Context): Notification {
        val stop = PendingIntent.getService(
            this,
            21,
            Intent(this, FloatingButtonService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val open = PendingIntent.getActivity(
            this,
            22,
            MainActivity.intent(this, listen = false),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, RecognitionNotifications.OVERLAY_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_recognize)
            .setColor(BRAND)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.floating_button_notification))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(open)
            .addAction(NotificationCompat.Action(0, context.getString(R.string.floating_button_off), stop))
            .build()
    }

    private fun foregroundType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }

    private inner class Overlay(
        private val onTap: () -> Unit,
    ) : android.content.ComponentCallbacks {
        private val windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        private val buttonSize = dp(56)
        private val touchSlop = ViewConfiguration.get(this@FloatingButtonService).scaledTouchSlop
        private val root = LinearLayout(this@FloatingButtonService).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        private val card = LinearLayout(this@FloatingButtonService).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(SURFACE)
            }
            elevation = dp(6).toFloat()
        }
        private val titleView = textView(15f, TEXT, bold = true)
        private val subtitleView = textView(13f, MUTED, bold = false)
        private val linkView = textView(13f, BRAND_LIGHT, bold = true).apply {
            setPadding(0, dp(6), 0, 0)
        }
        private val button = android.widget.FrameLayout(this@FloatingButtonService).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(BRAND)
            }
            outlineProvider = ViewOutlineProvider.BACKGROUND
            clipToOutline = true
            elevation = dp(10).toFloat()
            contentDescription = getString(R.string.floating_button)
            addView(
                ImageView(context).apply {
                    setImageResource(R.drawable.ic_qs_recognize)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    val pad = dp(14)
                    setPadding(pad, pad, pad, pad)
                },
                android.widget.FrameLayout.LayoutParams(buttonSize, buttonSize),
            )
        }
        private val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
        private var buttonX = 0
        private var buttonY = 0
        private var cardOnLeft = true
        private var pulse: ObjectAnimator? = null
        private var dragging = false
        private var downRawX = 0f
        private var downRawY = 0f
        private var originX = 0
        private var originY = 0
        private var trashRoot: View? = null
        private var trashArmed = false
        private var trashVisible = false
        private val trashSize = dp(64)

        fun attach(): Boolean {
            card.addView(titleView)
            card.addView(subtitleView)
            card.addView(linkView)
            root.addView(card, LinearLayout.LayoutParams(dp(210), LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(gap())
            root.addView(button, LinearLayout.LayoutParams(buttonSize, buttonSize))
            card.layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            loadPosition()
            button.setOnClickListener { onTap() }
            button.setOnTouchListener { _, event -> handleTouch(event) }
            applyPosition(reorderCard = true)
            return try {
                windowManager.addView(createTrash(), trashLayoutParams())
                windowManager.addView(root, params)
                registerComponentCallbacks(this)
                true
            } catch (_: Exception) {
                removeTrash()
                false
            }
        }

        fun detach() {
            setListening(false)
            unregisterComponentCallbacks(this)
            removeTrash()
            if (root.isAttachedToWindow) {
                try {
                    windowManager.removeView(root)
                } catch (_: Exception) {
                    // Already removed.
                }
            }
        }

        fun showCard(title: String, subtitle: String?, link: Pair<String, String>?, listening: Boolean) {
            titleView.text = title
            subtitleView.text = subtitle.orEmpty()
            subtitleView.visibility = if (subtitle.isNullOrBlank()) View.GONE else View.VISIBLE
            if (link == null) {
                linkView.visibility = View.GONE
                linkView.setOnClickListener(null)
            } else {
                linkView.visibility = View.VISIBLE
                linkView.text = link.first
                linkView.setOnClickListener { openLink(link.second) }
            }
            card.setOnClickListener {
                val phase = controller.phase.value
                val timestamp = (phase as? Phase.Match)?.track?.timestamp ?: 0L
                startActivity(MainActivity.intent(this@FloatingButtonService, listen = false, historyTimestamp = timestamp))
            }
            card.visibility = View.VISIBLE
            setListening(listening)
            applyPosition(reorderCard = true)
        }

        fun hideCard() {
            card.visibility = View.GONE
            setListening(false)
            applyPosition(reorderCard = true)
        }

        override fun onConfigurationChanged(newConfig: Configuration) {
            applyPosition(reorderCard = true)
        }

        @Deprecated("Deprecated in Java")
        override fun onLowMemory() = Unit

        private fun handleTouch(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragging = false
                    downRawX = event.rawX
                    downRawY = event.rawY
                    originX = buttonX
                    originY = buttonY
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) dragging = true
                    if (dragging) {
                        buttonX = originX + dx.toInt()
                        buttonY = originY + dy.toInt()
                        applyPosition(reorderCard = false)
                        syncTrash()
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (dragging) {
                        val remove = trashArmed
                        concealTrash()
                        dragging = false
                        if (remove) {
                            FloatingButton.disable(this@FloatingButtonService)
                        } else {
                            snapToEdge()
                        }
                    } else {
                        button.performClick()
                    }
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    concealTrash()
                    if (dragging) {
                        dragging = false
                        snapToEdge()
                    }
                    return true
                }
            }
            return false
        }

        private fun snapToEdge() {
            val (screenW, _) = screenSize()
            val margin = horizontalMargin()
            val nearerStart = buttonX + buttonSize / 2 < screenW / 2
            buttonX = if (nearerStart) margin else screenW - buttonSize - margin
            cardOnLeft = !nearerStart
            applyPosition(reorderCard = true)
            savePosition()
        }

        private fun loadPosition() {
            val (screenW, screenH) = screenSize()
            val saved = FloatingButton.position(this@FloatingButtonService)
            if (saved == null) {
                buttonX = screenW - buttonSize - horizontalMargin()
                buttonY = (screenH * 0.42f).toInt()
            } else {
                buttonX = (saved.first * screenW).toInt()
                buttonY = (saved.second * screenH).toInt()
            }
            clamp()
            cardOnLeft = buttonX + buttonSize / 2 >= screenW / 2
        }

        private fun savePosition() {
            val (screenW, screenH) = screenSize()
            if (screenW == 0 || screenH == 0) return
            FloatingButton.savePosition(
                this@FloatingButtonService,
                buttonX.toFloat() / screenW,
                buttonY.toFloat() / screenH,
            )
        }

        private fun applyPosition(reorderCard: Boolean) {
            val (screenW, screenH) = screenSize()
            clamp()
            if (reorderCard) {
                cardOnLeft = buttonX + buttonSize / 2 >= screenW / 2
            }
            root.layoutDirection = if (cardOnLeft) {
                View.LAYOUT_DIRECTION_LTR
            } else {
                View.LAYOUT_DIRECTION_RTL
            }
            val gap = root.getChildAt(1)
            gap.visibility = card.visibility
            root.measure(
                View.MeasureSpec.makeMeasureSpec(screenW, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(screenH, View.MeasureSpec.AT_MOST),
            )
            val extra = if (card.visibility == View.VISIBLE) {
                (root.measuredWidth - buttonSize).coerceAtLeast(0)
            } else {
                0
            }
            var x = if (card.visibility == View.VISIBLE && cardOnLeft) buttonX - extra else buttonX
            var y = buttonY - ((root.measuredHeight - buttonSize) / 2).coerceAtLeast(0)
            x = x.coerceIn(0, (screenW - root.measuredWidth).coerceAtLeast(0))
            y = y.coerceIn(0, (screenH - root.measuredHeight).coerceAtLeast(0))
            params.x = x
            params.y = y
            params.width = root.measuredWidth.coerceAtLeast(buttonSize)
            params.height = root.measuredHeight.coerceAtLeast(buttonSize)
            if (root.isAttachedToWindow) {
                try {
                    windowManager.updateViewLayout(root, params)
                } catch (_: Exception) {
                    // The window was removed while a drag was in progress.
                }
            }
        }

        private fun clamp() {
            val (screenW, screenH) = screenSize()
            val top = verticalMarginTop()
            val bottom = if (dragging) dp(4) else verticalMarginBottom()
            buttonX = buttonX.coerceIn(horizontalMargin(), (screenW - buttonSize - horizontalMargin()).coerceAtLeast(0))
            buttonY = buttonY.coerceIn(top, (screenH - buttonSize - bottom).coerceAtLeast(top))
        }

        private fun createTrash(): View {
            val icon = ImageView(this@FloatingButtonService).apply {
                setImageResource(R.drawable.ic_trash)
                scaleType = ImageView.ScaleType.FIT_CENTER
                val pad = dp(18)
                setPadding(pad, pad, pad, pad)
            }
            return android.widget.FrameLayout(this@FloatingButtonService).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(TRASH_IDLE)
                }
                outlineProvider = ViewOutlineProvider.BACKGROUND
                clipToOutline = true
                elevation = dp(8).toFloat()
                contentDescription = getString(R.string.floating_button_trash)
                visibility = View.INVISIBLE
                alpha = 0f
                addView(icon, android.widget.FrameLayout.LayoutParams(trashSize, trashSize))
                trashRoot = this
            }
        }

        private fun trashLayoutParams(): WindowManager.LayoutParams =
            WindowManager.LayoutParams(
                trashSize,
                trashSize,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                y = verticalMarginBottom()
            }

        private fun syncTrash() {
            if (buttonY + buttonSize / 2 < screenSize().second - dp(200)) {
                concealTrash()
                return
            }
            revealTrash()
            setTrashArmed(overTrash())
        }

        private fun overTrash(): Boolean {
            val (screenW, screenH) = screenSize()
            val buttonCenterX = buttonX + buttonSize / 2
            val buttonCenterY = buttonY + buttonSize / 2
            val trashCenterX = screenW / 2
            val trashCenterY = screenH - verticalMarginBottom() - trashSize / 2
            val dx = buttonCenterX - trashCenterX
            val dy = buttonCenterY - trashCenterY
            val reach = (buttonSize + trashSize) / 2
            return dx * dx + dy * dy <= reach * reach
        }

        private fun revealTrash() {
            val view = trashRoot ?: return
            if (trashVisible) return
            trashVisible = true
            view.animate().cancel()
            view.visibility = View.VISIBLE
            view.translationY = dp(18).toFloat()
            view.alpha = 0f
            view.animate().alpha(1f).translationY(0f).setDuration(140).start()
        }

        private fun concealTrash() {
            if (!trashVisible && !trashArmed) return
            trashVisible = false
            setTrashArmed(false)
            val view = trashRoot ?: return
            view.animate().cancel()
            view.animate().alpha(0f).translationY(dp(18).toFloat()).setDuration(100).withEndAction {
                if (!trashVisible) view.visibility = View.INVISIBLE
            }.start()
        }

        private fun setTrashArmed(armed: Boolean) {
            if (armed == trashArmed) return
            trashArmed = armed
            val view = trashRoot ?: return
            (view.background as? GradientDrawable)?.setColor(if (armed) TRASH_ARMED else TRASH_IDLE)
            val scale = if (armed) 1.16f else 1f
            view.scaleX = scale
            view.scaleY = scale
        }

        private fun removeTrash() {
            val view = trashRoot ?: return
            trashRoot = null
            trashVisible = false
            trashArmed = false
            view.animate().cancel()
            if (view.isAttachedToWindow) {
                try {
                    windowManager.removeView(view)
                } catch (_: Exception) {
                    // Already removed.
                }
            }
        }

        private fun setListening(active: Boolean) {
            if (active && pulse?.isRunning == true) return
            pulse?.cancel()
            pulse = null
            button.scaleX = 1f
            button.scaleY = 1f
            if (!active) return
            pulse = ObjectAnimator.ofPropertyValuesHolder(
                button,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.08f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.08f),
            ).apply {
                duration = 700
                repeatMode = ValueAnimator.REVERSE
                repeatCount = ValueAnimator.INFINITE
                start()
            }
        }

        private fun openLink(url: String) {
            val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return
            val scheme = uri.scheme?.lowercase() ?: return
            if (scheme != "https" && scheme != "http" && scheme != "spotify") return
            val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                startActivity(intent)
            } catch (_: Exception) {
                // No app can open this link.
            }
        }

        private fun screenSize(): Pair<Int, Int> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bounds = windowManager.currentWindowMetrics.bounds
                return bounds.width() to bounds.height()
            }
            @Suppress("DEPRECATION")
            val display = windowManager.defaultDisplay
            val point = android.graphics.Point()
            @Suppress("DEPRECATION")
            display.getRealSize(point)
            return point.x to point.y
        }

        private fun gap(): View = View(this@FloatingButtonService).apply {
            layoutParams = LinearLayout.LayoutParams(dp(8), 1)
            visibility = View.GONE
        }

        private fun textView(sizeSp: Float, color: Int, bold: Boolean): TextView =
            TextView(this@FloatingButtonService).apply {
                setTextColor(color)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
                if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
            }

        private fun horizontalMargin(): Int = dp(12)

        private fun verticalMarginTop(): Int {
            val id = resources.getIdentifier("status_bar_height", "dimen", "android")
            val status = if (id > 0) resources.getDimensionPixelSize(id) else dp(24)
            return status + dp(8)
        }

        private fun verticalMarginBottom(): Int = dp(48)
    }

    companion object {
        private const val ACTION_STOP = "dev.librezam.droid.action.STOP_FLOATING_BUTTON"
        private const val NOTIFICATION_ID = 1003
        private const val CARD_VISIBLE_MS = 8_000L
        private const val BRAND = 0xFF1A70D8.toInt()
        private const val BRAND_LIGHT = 0xFF4F95EC.toInt()
        private const val SURFACE = 0xF2171A21.toInt()
        private const val TEXT = 0xFFF1F3F7.toInt()
        private const val MUTED = 0xFF98A1B0.toInt()
        private const val TRASH_IDLE = 0xE6171A21.toInt()
        private const val TRASH_ARMED = 0xFFE5484D.toInt()

        fun start(context: android.content.Context) {
            val intent = Intent(context, FloatingButtonService::class.java)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: IllegalStateException) {
                // Background starts of this overlay are refused. The next foreground visit restores it.
            } catch (_: SecurityException) {
                // The special-use foreground service was not allowed.
            }
        }

        private fun isStartBlocked(error: Exception): Boolean {
            val name = error.javaClass.name
            return error is SecurityException ||
                name == "android.app.ForegroundServiceStartNotAllowedException" ||
                name == "android.app.InvalidForegroundServiceTypeException" ||
                name == "android.app.MissingForegroundServiceTypeException" ||
                name == "android.app.ForegroundServiceTypeException"
        }
    }
}

private fun Service.dp(value: Int): Int =
    (value * resources.displayMetrics.density).toInt()
