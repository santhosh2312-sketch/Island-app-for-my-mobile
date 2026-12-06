package com.santhosh.island

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.min
import kotlin.math.roundToInt

enum class Mode(val wDp: Float, val hDp: Float) {
    HIDDEN(0f, 0f),
    COMPACT(190f, 34f),   // small pill: art on the left, equalizer on the right, camera in the middle
    NOTE(340f, 82f),      // notification card
    EXPANDED(340f, 188f)  // full music / video controls
}

/**
 * The island itself. The overlay WINDOW is resized every animation frame so the black pill
 * grows/shrinks around the camera, with a slight overshoot for the Apple "spring" feel.
 */
class IslandView(
    ctx: Context,
    private val wm: WindowManager,
    private val lp: WindowManager.LayoutParams
) : FrameLayout(ctx) {

    var onTap: (() -> Unit)? = null
    var onPrev: (() -> Unit)? = null
    var onNext: (() -> Unit)? = null
    var onPlayPause: (() -> Unit)? = null

    private val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
    private val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT

    private var mode = Mode.HIDDEN
    private var curW = 0f
    private var curH = 0f
    private var curR = 0f
    private var anim: ValueAnimator? = null

    // compact
    private val compact = LinearLayout(context)
    private val cArt = ImageView(context)
    private val cEq = EqualizerView(context)

    // notification card
    private val noteBox = LinearLayout(context)
    private val nIcon = ImageView(context)
    private val nTitle = label(15f, Color.WHITE, bold = true)
    private val nText = label(13f, 0xFFC8C8C8.toInt(), lines = 2)

    // expanded player
    private val big = LinearLayout(context)
    private val bArt = ImageView(context)
    private val bTitle = label(16f, Color.WHITE, bold = true)
    private val bArtist = label(13f, 0xFFB0B0B0.toInt())
    private val bEq = EqualizerView(context)
    private val bProgress = ProgressBarView(context)
    private val bElapsed = label(11f, 0xFF8E8E93.toInt())
    private val bTotal = label(11f, 0xFF8E8E93.toInt())
    private val bPrev = ControlButton(context, ControlButton.PREV)
    private val bPlay = ControlButton(context, ControlButton.PLAY)
    private val bNext = ControlButton(context, ControlButton.NEXT)

    init {
        setBackgroundColor(Color.BLACK)
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(
                    0, 0,
                    curW.roundToInt().coerceAtLeast(1),
                    curH.roundToInt().coerceAtLeast(1),
                    curR
                )
            }
        }
        visibility = INVISIBLE
        buildCompact()
        buildNote()
        buildBig()
        setOnClickListener { onTap?.invoke() }
    }

    // ---------- helpers ----------

    private fun dp(v: Float) = v * resources.displayMetrics.density
    private fun dpi(v: Float) = dp(v).roundToInt()
    private fun maxW(): Float = resources.displayMetrics.widthPixels - dp(24f)
    private fun wFor(m: Mode): Float = min(dp(m.wDp), maxW())

    private fun label(sizeSp: Float, color: Int, bold: Boolean = false, lines: Int = 1) =
        TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            maxLines = lines
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
        }

    private fun clipRound(v: View, rDp: Float) {
        v.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, dp(rDp))
            }
        }
        v.clipToOutline = true
    }

    // ---------- layouts ----------

    private fun buildCompact() {
        compact.orientation = LinearLayout.HORIZONTAL
        compact.gravity = Gravity.CENTER_VERTICAL
        compact.setPadding(dpi(14f), 0, dpi(14f), 0)
        cArt.scaleType = ImageView.ScaleType.CENTER_CROP
        clipRound(cArt, 6f)
        compact.addView(cArt, LinearLayout.LayoutParams(dpi(22f), dpi(22f)))
        compact.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        compact.addView(cEq, LinearLayout.LayoutParams(dpi(20f), dpi(14f)))
        compact.visibility = GONE
        addView(
            compact,
            FrameLayout.LayoutParams(wFor(Mode.COMPACT).roundToInt(), dpi(Mode.COMPACT.hDp), Gravity.CENTER)
        )
    }

    private fun buildNote() {
        noteBox.orientation = LinearLayout.HORIZONTAL
        noteBox.gravity = Gravity.CENTER_VERTICAL
        noteBox.setPadding(dpi(16f), dpi(10f), dpi(16f), dpi(10f))
        nIcon.scaleType = ImageView.ScaleType.CENTER_CROP
        clipRound(nIcon, 11f)
        noteBox.addView(nIcon, LinearLayout.LayoutParams(dpi(44f), dpi(44f)))

        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        col.addView(nTitle)
        col.addView(nText, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dpi(2f) })
        noteBox.addView(col, LinearLayout.LayoutParams(0, WRAP, 1f).apply { leftMargin = dpi(12f) })

        noteBox.visibility = GONE
        addView(
            noteBox,
            FrameLayout.LayoutParams(wFor(Mode.NOTE).roundToInt(), dpi(Mode.NOTE.hDp), Gravity.CENTER)
        )
    }

    private fun buildBig() {
        big.orientation = LinearLayout.VERTICAL
        big.setPadding(dpi(20f), dpi(16f), dpi(20f), dpi(8f))

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        bArt.scaleType = ImageView.ScaleType.CENTER_CROP
        clipRound(bArt, 14f)
        row.addView(bArt, LinearLayout.LayoutParams(dpi(62f), dpi(62f)))

        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        col.addView(bTitle)
        col.addView(bArtist, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dpi(3f) })
        row.addView(col, LinearLayout.LayoutParams(0, WRAP, 1f).apply {
            leftMargin = dpi(14f)
            rightMargin = dpi(10f)
        })
        row.addView(bEq, LinearLayout.LayoutParams(dpi(22f), dpi(18f)))
        big.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))

        big.addView(bProgress, LinearLayout.LayoutParams(MATCH, dpi(4f)).apply { topMargin = dpi(14f) })

        val times = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        times.addView(bElapsed, LinearLayout.LayoutParams(0, WRAP, 1f))
        times.addView(bTotal)
        big.addView(times, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dpi(6f) })

        val controls = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        controls.addView(bPrev, LinearLayout.LayoutParams(dpi(56f), dpi(48f)))
        controls.addView(bPlay, LinearLayout.LayoutParams(dpi(64f), dpi(48f)).apply {
            leftMargin = dpi(16f)
            rightMargin = dpi(16f)
        })
        controls.addView(bNext, LinearLayout.LayoutParams(dpi(56f), dpi(48f)))
        big.addView(controls, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dpi(6f) })

        bPrev.setOnClickListener { onPrev?.invoke() }
        bPlay.setOnClickListener { onPlayPause?.invoke() }
        bNext.setOnClickListener { onNext?.invoke() }

        big.visibility = GONE
        addView(
            big,
            FrameLayout.LayoutParams(wFor(Mode.EXPANDED).roundToInt(), dpi(Mode.EXPANDED.hDp), Gravity.CENTER)
        )
    }

    // ---------- data ----------

    fun bindMedia(i: MediaInfo) {
        val art = i.art
        if (art != null) {
            cArt.setImageBitmap(art)
            bArt.setImageBitmap(art)
        } else {
            cArt.setImageDrawable(i.appIcon)
            bArt.setImageDrawable(i.appIcon)
        }
        bTitle.text = i.title.ifBlank { "Playing" }
        bArtist.text = i.artist
        cEq.color = i.accent
        bEq.color = i.accent
        cEq.active = i.playing
        bEq.active = i.playing
        bProgress.color = i.accent
        bPlay.kind = if (i.playing) ControlButton.PAUSE else ControlButton.PLAY
        bPlay.invalidate()
        updateProgress(i)
    }

    fun updateProgress(i: MediaInfo) {
        val dur = i.durationMs
        val pos = i.positionNow()
        bProgress.progress = if (dur > 0) pos.toFloat() / dur else 0f
        bElapsed.text = fmt(pos)
        bTotal.text = if (dur > 0) fmt(dur) else ""
    }

    fun bindNote(n: NoteInfo) {
        nIcon.setImageDrawable(n.icon)
        nTitle.text = n.title.ifBlank { n.appName }
        nText.text = n.text
        nText.visibility = if (n.text.isBlank()) GONE else VISIBLE
    }

    private fun fmt(ms: Long): String {
        val s = (ms / 1000).toInt()
        return "%d:%02d".format(s / 60, s % 60)
    }

    // ---------- modes & animation ----------

    fun setMode(m: Mode) {
        if (m == mode) return
        val old = mode
        mode = m
        if (m == Mode.HIDDEN) {
            hide()
            return
        }
        val tw = wFor(m)
        val th = dp(m.hDp)
        val tr = min(th / 2f, dp(if (m == Mode.COMPACT) 17f else 36f))

        if (old == Mode.HIDDEN && visibility != VISIBLE) {
            anim?.cancel()
            curW = dp(120f); curH = dp(28f); curR = dp(14f)
            alpha = 0f
            visibility = VISIBLE
            applySize()
        }
        animateTo(tw, th, tr, 1f, 430, OvershootInterpolator(0.9f), null)
        showContent(
            when (m) {
                Mode.COMPACT -> compact
                Mode.NOTE -> noteBox
                else -> big
            }
        )
    }

    private fun hide() {
        for (v in listOf(compact, noteBox, big)) {
            v.animate().cancel()
            v.animate().setStartDelay(0).alpha(0f).setDuration(120).start()
        }
        animateTo(dp(110f), dp(26f), dp(13f), 0f, 280, AccelerateInterpolator()) {
            visibility = INVISIBLE
            compact.visibility = GONE
            noteBox.visibility = GONE
            big.visibility = GONE
            lp.width = 1
            lp.height = 1
            try { wm.updateViewLayout(this, lp) } catch (e: Exception) {}
        }
    }

    private fun showContent(target: View) {
        for (v in listOf(compact, noteBox, big)) {
            v.animate().cancel()
            if (v === target) {
                if (v.visibility != VISIBLE) {
                    v.alpha = 0f
                    v.visibility = VISIBLE
                }
                v.animate().setStartDelay(140).alpha(1f).setDuration(220).start()
            } else if (v.visibility == VISIBLE) {
                v.animate().setStartDelay(0).alpha(0f).setDuration(110)
                    .withEndAction { v.visibility = GONE }.start()
            }
        }
    }

    private fun animateTo(
        tw: Float, th: Float, tr: Float, ta: Float,
        dur: Long, interp: TimeInterpolator, onEnd: (() -> Unit)?
    ) {
        anim?.cancel()
        val sw = curW
        val sh = curH
        val sr = curR
        val sa = alpha
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = dur
            interpolator = interp
            addUpdateListener {
                val t = it.animatedValue as Float
                curW = sw + (tw - sw) * t
                curH = sh + (th - sh) * t
                curR = (sr + (tr - sr) * t).coerceIn(0f, curH / 2f)
                alpha = (sa + (ta - sa) * (t * 2f).coerceIn(0f, 1f)).coerceIn(0f, 1f)
                applySize()
            }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(a: Animator) { cancelled = true }
                override fun onAnimationEnd(a: Animator) { if (!cancelled) onEnd?.invoke() }
            })
            start()
        }
    }

    private fun applySize() {
        lp.width = curW.roundToInt().coerceAtLeast(1)
        lp.height = curH.roundToInt().coerceAtLeast(1)
        if (isAttachedToWindow) {
            try { wm.updateViewLayout(this, lp) } catch (e: Exception) {}
        }
        invalidateOutline()
    }
}
