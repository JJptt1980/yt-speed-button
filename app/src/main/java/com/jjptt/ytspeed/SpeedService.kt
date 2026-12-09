package com.jjptt.ytspeed

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast

class SpeedService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var speedPanel: LinearLayout? = null
    private val labels = listOf("1×", "1.5×", "2×")
    private val values = listOf("1", "1.5", "2")
    private var runId = 0

    override fun onServiceConnected() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        refreshOverlay()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        refreshOverlay()
    }

    override fun onInterrupt() = hideOverlay()

    override fun onDestroy() {
        hideOverlay()
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun refreshOverlay() {
        val root = rootInActiveWindow
        val youtube = root?.packageName?.toString() == YOUTUBE
        if (youtube) showOverlay() else hideOverlay()
        root?.recycle()
    }

    private fun hasFullscreenDescription(root: AccessibilityNodeInfo): Boolean {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val desc = node.contentDescription?.toString().orEmpty()
            if (listOf("結束全螢幕", "退出全螢幕", "Exit full screen").any { desc.contains(it, true) }) return true
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::addLast)
        }
        return false
    }

    private fun isLandscapeFullscreen(root: AccessibilityNodeInfo): Boolean {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager?.defaultDisplay?.getRealMetrics(metrics)
        val bounds = Rect()
        root.getBoundsInScreen(bounds)
        return metrics.widthPixels > metrics.heightPixels && bounds.width() >= metrics.widthPixels * 0.95f && bounds.height() >= metrics.heightPixels * 0.95f
    }

    private fun showOverlay() {
        if (speedPanel != null) return
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        labels.forEachIndexed { index, label ->
            panel.addView(Button(this).apply {
                text = label
                textSize = 13f
                alpha = 0.72f
                setPadding(0, 0, 0, 0)
                setOnClickListener { startSpeedChange(values[index]) }
            }, LinearLayout.LayoutParams(dp(48), dp(48)))
        }
        panel.addView(Button(this).apply {
            text = "🔀"
            textSize = 13f
            alpha = 0.72f
            setPadding(0, 0, 0, 0)
            setOnClickListener { startShuffle() }
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
        val params = WindowManager.LayoutParams(
            dp(48), dp(192), WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL; x = dp(8) }
        try {
            windowManager?.addView(panel, params)
            speedPanel = panel
        } catch (e: Exception) {
            Log.d(TAG, "顯示速度按鈕失敗: ${e.message}")
        }
    }

    private fun hideOverlay() {
        speedPanel?.let { view ->
            try { windowManager?.removeView(view) } catch (_: Exception) { }
        }
        speedPanel = null
    }

    private var inOpera = false
    private var savedTitle: String? = null

    private fun openUrl(url: String) = startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
        .setPackage(YOUTUBE).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))

    /** 依畫面順序（深度優先）列出文字 */
    private fun textsInOrder(): List<Pair<String, AccessibilityNodeInfo>> {
        val out = mutableListOf<Pair<String, AccessibilityNodeInfo>>()
        fun walk(n: AccessibilityNodeInfo) {
            n.text?.toString()?.let { out.add(it to n) }
            for (i in 0 until n.childCount) n.getChild(i)?.let(::walk)
        }
        rootInActiveWindow?.let(::walk)
        return out
    }

    private fun firstHistoryTitle(): String? {
        val t = textsInOrder().map { it.first }
        val start = t.indexOfFirst { it == "搜尋觀看記錄" }
        if (start < 0) return null
        val rest = t.drop(start + 1).takeWhile { it != "首頁" && it != "Home" }
        val i = rest.indexOfFirst { Regex("^[0-9]+(:[0-9]+)+$").matches(it) }
        return if (i >= 0) rest.getOrNull(i + 1) else null
    }

    private fun startShuffle() {
        val id = ++runId
        val title = savedTitle
        if (inOpera && title != null) {
            Log.d(TAG, "回到上一支：$title")
            openUrl("https://www.youtube.com/feed/history")
            findTitle(id, title, 0)
            inOpera = false
            return
        }
        Log.d(TAG, "先記下目前影片")
        openUrl("https://www.youtube.com/feed/history")
        recordTitle(id, android.os.SystemClock.uptimeMillis() + 6_000L)
    }

    private fun recordTitle(id: Int, end: Long) {
        if (id != runId) return
        val t = firstHistoryTitle()
        if (t == null && android.os.SystemClock.uptimeMillis() < end) { handler.postDelayed({ recordTitle(id, end) }, 300); return }
        savedTitle = t
        inOpera = true
        Log.d(TAG, "記下：$t")
        playOpera(id)
    }

    private fun findTitle(id: Int, title: String, tries: Int) {
        if (id != runId) return
        val hit = textsInOrder().firstOrNull { it.first == title }?.second
        if (hit != null) {
            var c: AccessibilityNodeInfo? = hit
            while (c != null && !c.isClickable) c = c.parent
            c?.let { Log.d(TAG, "點回：$title"); it.performAction(AccessibilityNodeInfo.ACTION_CLICK) }
            return
        }
        if (tries > 20) { Toast.makeText(this, "觀看記錄裡找不到上一支影片", Toast.LENGTH_SHORT).show(); return }
        if (tries > 4 && tries % 3 == 0) {
            val q = ArrayDeque<AccessibilityNodeInfo>(); rootInActiveWindow?.let(q::add)
            while (q.isNotEmpty()) { val n = q.removeFirst(); if (n.isScrollable) { n.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD); break }; for (i in 0 until n.childCount) n.getChild(i)?.let(q::addLast) }
        }
        handler.postDelayed({ findTitle(id, title, tries + 1) }, 400)
    }

    private fun playOpera(id: Int) {
        when {
            false -> {}
            else -> {
                startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtube.com/feed/playlists"))
                    .setPackage(YOUTUBE).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                pollTap(id, listOf("播放清單 - $MY_PLAYLIST"), android.os.SystemClock.uptimeMillis() + 8_000L) {
                    pollTap(id, listOf("全部播放", "Play all"), android.os.SystemClock.uptimeMillis() + 8_000L) {
                        pollShuffle(id, android.os.SystemClock.uptimeMillis() + 8_000L)
                    }
                }
            }
        }
    }

    private fun skipNext() {
        val audio = getSystemService(AUDIO_SERVICE) as android.media.AudioManager
        audio.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_NEXT))
        audio.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_MEDIA_NEXT))
        val id = runId
        handler.postDelayed({ goFullscreen(id, 0) }, 2_500)
    }

    private fun boundsOf(terms: List<String>): Rect? {
        val root = rootInActiveWindow ?: return null
        val node = findNode(root, terms, exact = true, videoOnly = false)
        root.recycle()
        node ?: return null
        val r = Rect(); node.getBoundsInScreen(r); node.recycle()
        return r
    }

    private fun tapAt(x: Float, y: Float) {
        val path = Path().apply { moveTo(x, y) }
        dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 60)).build(), null, null)
    }

    private fun goFullscreen(id: Int, tries: Int) {
        Log.d(TAG, "全螢幕開始 $tries id=$id runId=$runId")
        if (id != runId || tries > 12) return
        if (boundsOf(listOf("結束全螢幕模式", "Exit full screen")) != null) return
        val btn = boundsOf(listOf("進入全螢幕模式", "Enter full screen"))
        val player = boundsOf(listOf("影片播放器", "Video player"))
        val mini = boundsOf(listOf("最小化的播放器", "Minimized player"))
        Log.d(TAG, "全螢幕檢查 $tries: btn=$btn player=$player mini=$mini")
        if (mini != null && player != null && player.width() < 800) { tapAt(mini.exactCenterX(), mini.exactCenterY()); handler.postDelayed({ goFullscreen(id, tries + 1) }, 1_000); return }
        if (btn != null && player == null) { tapAt(btn.exactCenterX(), btn.exactCenterY()); handler.postDelayed({ goFullscreen(id, tries + 1) }, 1_000); return }
        if (btn == null && player == null) {
            val m = resources.displayMetrics
            Log.d(TAG, "全螢幕：點影片區再點固定位置")
            val w = m.widthPixels.toFloat(); val h = m.heightPixels.toFloat()
            if (h > w) {
                // 直拿：影片在最上面滿寬 16:9，全螢幕鈕在影片右下角
                val top = h * (138f / 2800f); val bottom = top + w * 9f / 16f
                tapAt(w * 0.5f, (top + bottom) / 2f)
                handler.postDelayed({ tapAt(w - w * (98f / 1260f), bottom - w * (79f / 1260f)) }, 500)
            } else {
                tapAt(w * 0.35f, h * 0.36f)
                handler.postDelayed({ tapAt(w * (1299f / 1920f), h * (779f / 1200f)) }, 500)
            }
            return
        }
        if (btn == null) {
            tapAt(player!!.exactCenterX(), player.exactCenterY())
            handler.postDelayed({ goFullscreen(id, tries + 1) }, 600); return
        }
        tapAt(btn.exactCenterX(), btn.exactCenterY())
        handler.postDelayed({ goFullscreen(id, tries + 1) }, 1_500)
    }

    private fun pollTap(id: Int, terms: List<String>, end: Long, next: () -> Unit) {
        if (id != runId) return
        val root = rootInActiveWindow
        val node = root?.let { findNode(it, terms, false, false) }
        root?.recycle()
        if (node != null) { clickNode(node); handler.postDelayed(next, 600) }
        else if (android.os.SystemClock.uptimeMillis() < end) handler.postDelayed({ pollTap(id, terms, end, next) }, RETRY_MS)
        else Toast.makeText(this, "找不到「${terms.first()}」", Toast.LENGTH_SHORT).show()
    }

    private fun pollShuffle(id: Int, end: Long) {
        if (id != runId) return
        val root = rootInActiveWindow
        val node = root?.let { findNode(it, listOf("隨機播放", "Shuffle"), false, false) }
        val panel = if (node == null) root?.let { findNode(it, listOf("顯示播放清單影片", "Show playlist videos"), false, false) } else null
        root?.recycle()
        if (node != null) { clickNode(node); handler.postDelayed({ skipNext() }, 1_000) }
        else if (panel != null) { clickNode(panel); handler.postDelayed({ pollShuffle(id, end) }, 400) }
        else if (android.os.SystemClock.uptimeMillis() < end) handler.postDelayed({ pollShuffle(id, end) }, RETRY_MS)
        else Toast.makeText(this, "找不到隨機播放鈕", Toast.LENGTH_SHORT).show()
    }

    private fun startSpeedChange(target: String) {
        val id = ++runId
        val end = android.os.SystemClock.uptimeMillis() + STEP_TIMEOUT_MS
        val root = rootInActiveWindow
        val controlNode = root?.let { findNode(it, listOf("更多選項", "More options"), false, false) }
        val controlsVisible = controlNode != null
        controlNode?.recycle()
        root?.recycle()
        if (controlsVisible) findVideoControl(id, target, end)
        else tapVideoCenter { handler.post { findVideoControl(id, target, end) } }
    }

    private fun findVideoControl(id: Int, target: String, end: Long) {
        if (id != runId) return
        val root = rootInActiveWindow
        if (root != null) {
            val node = findNode(root, listOf("更多選項", "More options"), exact = false, videoOnly = false)
            root.recycle()
            if (node != null) {
                clickNode(node)
                waitAndFind(id, target, 1)
                return
            }
        }
        if (android.os.SystemClock.uptimeMillis() >= end) {
            Log.d(TAG, "步驟 b 找不到符合節點")
            Toast.makeText(this, "找不到 YouTube 選單，請先點一下影片", Toast.LENGTH_SHORT).show()
        } else handler.postDelayed({ findVideoControl(id, target, end) }, RETRY_MS)
    }

    private fun waitAndFind(id: Int, target: String, step: Int) {
        val end = android.os.SystemClock.uptimeMillis() + STEP_TIMEOUT_MS
        pollStep(id, target, step, end)
    }

    private fun pollStep(id: Int, target: String, step: Int, end: Long) {
        if (id != runId) return
        val root = rootInActiveWindow
        if (root != null) {
            val terms = if (step == 1) listOf("播放速度", "Playback speed") else speedTerms(target)
            val node = findNode(root, terms, exact = step == 2, videoOnly = false, targetValue = target.takeIf { step == 2 })
            root.recycle()
            if (node != null) {
                clickNode(node)
                if (step == 1) waitAndFind(id, target, 2)
                else handler.postDelayed({
                    val current = rootInActiveWindow
                    if (current != null) {
                        if (treeHasText(current, listOf("播放速度", "Playback speed", "正常", "Normal", "1.5x", "2x"))) performGlobalAction(GLOBAL_ACTION_BACK)
                        current.recycle()
                    }
                }, 250)
                return
            }
        }
        if (android.os.SystemClock.uptimeMillis() >= end) {
            Log.d(TAG, "步驟 $step 找不到符合節點")
            Toast.makeText(this, "找不到 YouTube 選單，請先點一下影片", Toast.LENGTH_SHORT).show()
        } else handler.postDelayed({ pollStep(id, target, step, end) }, RETRY_MS)
    }

    private fun speedTerms(target: String): List<String> = when (target) {
        "1" -> listOf("正常", "Normal", "1x", "1×", "1", "1 倍")
        "1.5" -> listOf("1.5", "1.5x", "1.5×", "1.5 倍")
        else -> listOf("2", "2x", "2×", "2 倍")
    }

    private fun findNode(root: AccessibilityNodeInfo, terms: List<String>, exact: Boolean, videoOnly: Boolean, targetValue: String? = null): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val text = node.text?.toString().orEmpty()
            val desc = node.contentDescription?.toString().orEmpty()
            val combined = "$text $desc".trim()
            Log.d(TAG, "節點文字: ${if (combined.isEmpty()) "<空>" else combined}")
            val normalized = combined.lowercase().replace("×", "x").replace(" 倍", "x").replace(" ", "")
            val wanted = if (targetValue == "1") listOf("正常", "normal", "1x", "1") else terms.map { it.lowercase().replace("×", "x").replace(" 倍", "x").replace(" ", "") }
            val matches = if (targetValue != null) Regex("^\\Q" + (if (targetValue.contains(".")) targetValue else "$targetValue.0") + "\\E(,| |x|$)").containsMatchIn(combined) else if (exact) wanted.any { normalized == it } else terms.any { combined.contains(it, true) }
            val inVideo = !videoOnly || isVideoArea(node)
            if (matches && inVideo) {
                var candidate: AccessibilityNodeInfo? = node
                while (candidate != null && !candidate.isClickable) {
                    val parent = candidate.parent
                    candidate.recycle()
                    candidate = parent
                }
                if (candidate != null) return AccessibilityNodeInfo.obtain(candidate)
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::addLast)
        }
        return null
    }

    private fun isVideoArea(node: AccessibilityNodeInfo): Boolean {
        val rect = Rect()
        node.getBoundsInScreen(rect)
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager?.defaultDisplay?.getRealMetrics(metrics)
        return rect.centerX() in (metrics.widthPixels / 8)..(metrics.widthPixels * 7 / 8) && rect.centerY() in (metrics.heightPixels / 8)..(metrics.heightPixels * 7 / 8)
    }

    private fun clickNode(node: AccessibilityNodeInfo) {
        Log.d(TAG, "點擊節點: ${node.text ?: node.contentDescription ?: "<空>"}")
        node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        node.recycle()
    }

    private fun treeHasText(root: AccessibilityNodeInfo, terms: List<String>): Boolean {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val text = "${node.text ?: ""} ${node.contentDescription ?: ""}"
            if (terms.any { text.contains(it, true) }) return true
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::addLast)
        }
        return false
    }

    private fun tapVideoCenter(onComplete: () -> Unit) {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager?.defaultDisplay?.getRealMetrics(metrics)
        val path = Path().apply { moveTo(metrics.widthPixels / 2f, metrics.heightPixels / 2f) }
        val gesture = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 80)).build()
        dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) = onComplete()
            override fun onCancelled(gestureDescription: GestureDescription?) = onComplete()
        }, null)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val TAG = "YTSpeed"
        private const val MY_PLAYLIST = "歌劇 40"
        private const val YOUTUBE = "com.google.android.youtube"
        private const val STEP_TIMEOUT_MS = 2_000L
        private const val RETRY_MS = 150L
    }
}
