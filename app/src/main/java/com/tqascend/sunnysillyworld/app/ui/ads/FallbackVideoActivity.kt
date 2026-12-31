package com.tqascend.sunnysillyworld.app.ui.ads

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.VideoView
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable

/**
 * Phát video quảng bá Super NoAds (res/raw/super_noads.mp4) thay cho inter / reward khi không tải được quảng cáo.
 * Phát hết video rồi tự đóng (người gọi chuyển màn). Video lỗi / thiếu file thì đóng ngay.
 */
class FallbackVideoActivity : android.app.Activity() {

    private lateinit var video: VideoView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val res = videoRes(this)
        if (res == 0) { finishOk(); return }

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        video = VideoView(this).apply {
            setVideoURI(Uri.parse("android.resource://$packageName/$res"))
            setOnCompletionListener { finishOk() }
            setOnErrorListener { _, _, _ -> finishOk(); true }
        }
        root.addView(video, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        if (intent.getBooleanExtra(EXTRA_SKIPPABLE, false)) root.addView(skipButton(), FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply {
            val d = resources.displayMetrics.density
            setMargins(0, (36 * d).toInt(), (16 * d).toInt(), 0)
        })

        setContentView(root)
        video.start()
    }

    override fun onPause() { super.onPause(); if (::video.isInitialized) video.pause() }
    override fun onResume() { super.onResume(); if (::video.isInitialized && !video.isPlaying) video.start() }

    /** Nút "Bỏ qua": đếm ngược [SKIP_AFTER_SEC] giây rồi mới bấm được. */
    private var canSkip = false
    private fun skipButton(): TextView {
        val d = resources.displayMetrics.density
        val label = getString(com.tqascend.sunnysillyworld.app.R.string.skip)
        return TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 15f; setTypeface(typeface, Typeface.BOLD)
            background = GradientDrawable().apply { cornerRadius = 50 * d; setColor(0x99000000.toInt()); setStroke((1 * d).toInt(), 0x66FFFFFF) }
            setPadding((16 * d).toInt(), (8 * d).toInt(), (16 * d).toInt(), (8 * d).toInt())
            var left = SKIP_AFTER_SEC
            val tick = object : Runnable {
                override fun run() {
                    if (left > 0) { text = "$label ($left)"; alpha = 0.7f; left--; postDelayed(this, 1000) }
                    else { text = "$label  ›"; alpha = 1f; canSkip = true }
                }
            }
            post(tick)
            setOnClickListener { if (canSkip) finishOk() }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // chỉ video có nút Bỏ qua (Splash) mới cho Back sau khi hết đếm ngược; video thay quảng cáo phải xem hết
        if (canSkip) finishOk()
    }

    private fun finishOk() { setResult(RESULT_OK); finish() }

    companion object {
        /** true = có nút "Bỏ qua" (dùng cho video sau Splash). */
        const val EXTRA_SKIPPABLE = "skippable"
        const val SKIP_AFTER_SEC = 5

        /** ID của res/raw/super_noads; 0 nếu chưa chép file video vào project. */
        fun videoRes(ctx: Context): Int = ctx.resources.getIdentifier("super_noads", "raw", ctx.packageName)
    }
}
