package com.tqascend.sunnysillyworld.app.util

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Hiệu ứng âm thanh tự tổng hợp (không cần file mp3): lúc mở app sinh các file WAV ngắn vào cache
 * rồi nạp vào SoundPool để phát nhanh, phát chồng nhiều tiếng cùng lúc.
 */
object Sfx {
    const val SHOT = "shot"; const val POP = "pop"; const val THUD = "thud"; const val SPLAT = "splat"
    const val SCREAM = "scream"; const val STARTLE = "startle"; const val JUMP = "jump"; const val SPRING = "spring"
    const val CRACK = "crack"; const val PLACE = "place"; const val FAIL = "fail"; const val DING = "ding"; const val WHOOSH = "whoosh"

    private const val RATE = 22050
    private var pool: SoundPool? = null
    private val ids = HashMap<String, Int>()

    fun init(ctx: Context) {
        if (pool != null) return
        val p = SoundPool.Builder().setMaxStreams(8)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .build()
        pool = p
        thread(name = "sfx-gen") {
            val dir = File(ctx.cacheDir, "sfx").apply { mkdirs() }
            sounds().forEach { (name, gen) ->
                val f = File(dir, "$name.wav")
                if (!f.exists()) writeWav(f, gen())
                synchronized(ids) { ids[name] = p.load(f.absolutePath, 1) }
            }
        }
    }

    fun play(name: String, volume: Float = 1f, rate: Float = 1f) {
        val id = synchronized(ids) { ids[name] } ?: return
        pool?.play(id, volume, volume, 1, 0, rate.coerceIn(0.5f, 2f))
    }

    // ── Tổng hợp âm ─────────────────────────────────────────────────────────
    private fun buf(sec: Float) = FloatArray((sec * RATE).toInt())
    private fun t(i: Int) = i.toFloat() / RATE

    private fun sounds(): List<Pair<String, () -> FloatArray>> = listOf(
        SHOT to {
            // tiếng súng: tiếng nổ (nhiễu tắt nhanh) + tiếng trầm "bùm"
            val r = Random(1); val b = buf(0.45f); var lp = 0f
            for (i in b.indices) {
                val tt = t(i)
                val noise = r.nextFloat() * 2 - 1
                lp += (noise - lp) * 0.35f
                val crack = noise * exp(-tt * 38f)
                val body = lp * exp(-tt * 9f) * 0.9f
                val boom = sin(2 * PI * (110 - 60 * tt) * tt).toFloat() * exp(-tt * 12f)
                b[i] = (crack * 0.9f + body + boom * 0.8f) * 0.8f
            }
            b
        },
        POP to {
            val r = Random(2); val b = buf(0.12f)
            for (i in b.indices) { val tt = t(i); b[i] = (sin(2 * PI * (900 - 3000 * tt) * tt).toFloat() * 0.7f + (r.nextFloat() * 2 - 1) * 0.5f) * exp(-tt * 40f) }
            b
        },
        THUD to {
            val r = Random(3); val b = buf(0.22f)
            for (i in b.indices) { val tt = t(i); b[i] = (sin(2 * PI * (140 - 200 * tt) * tt).toFloat() + (r.nextFloat() * 2 - 1) * 0.3f) * exp(-tt * 18f) * 0.9f }
            b
        },
        SPLAT to {
            val r = Random(4); val b = buf(0.3f); var lp = 0f
            for (i in b.indices) { val tt = t(i); lp += ((r.nextFloat() * 2 - 1) - lp) * 0.15f; b[i] = lp * 3f * exp(-tt * 12f) * (1 + sin(2 * PI * 30 * tt).toFloat() * 0.5f) }
            b
        },
        SCREAM to {
            // tiếng hét kiểu hoạt hình: sóng răng cưa cao, rung giọng, cao dần rồi tụt
            val r = Random(5); val b = buf(1.8f); var phase = 0.0
            for (i in b.indices) {
                val tt = t(i)
                val pitch = 620 + 260 * sin(PI * tt / 1.8) + 45 * sin(2 * PI * 9 * tt)
                phase += pitch / RATE
                val saw = (2 * (phase - Math.floor(phase + 0.5))).toFloat()
                val env = minOf(1f, tt * 12f) * minOf(1f, (1.8f - tt) * 3f)
                b[i] = (saw * 0.55f + (r.nextFloat() * 2 - 1) * 0.12f) * env
            }
            b
        },
        STARTLE to {
            val b = buf(0.35f); var phase = 0.0
            for (i in b.indices) { val tt = t(i); phase += (400 + 2200 * tt) / RATE; b[i] = sin(2 * PI * phase).toFloat() * minOf(1f, (0.35f - tt) * 8f) * 0.6f }
            b
        },
        JUMP to {
            val b = buf(0.18f); var phase = 0.0
            for (i in b.indices) { val tt = t(i); phase += (280 + 1800 * tt) / RATE; b[i] = sin(2 * PI * phase).toFloat() * exp(-tt * 10f) * 0.6f }
            b
        },
        SPRING to {
            val b = buf(0.5f); var phase = 0.0
            for (i in b.indices) { val tt = t(i); phase += (300 + 900 * tt + 120 * sin(2 * PI * 18 * tt)) / RATE; b[i] = sin(2 * PI * phase).toFloat() * exp(-tt * 4f) * 0.6f }
            b
        },
        CRACK to {
            val r = Random(6); val b = buf(0.3f)
            for (i in b.indices) { val tt = t(i); val burst = if ((i / 300) % 3 == 0) 1f else 0.25f; b[i] = (r.nextFloat() * 2 - 1) * burst * exp(-tt * 9f) * 0.8f }
            b
        },
        PLACE to {
            val r = Random(7); val b = buf(0.25f)
            for (i in b.indices) { val tt = t(i); b[i] = (sin(2 * PI * 90 * tt).toFloat() * 0.9f + (r.nextFloat() * 2 - 1) * 0.25f) * exp(-tt * 20f) }
            b
        },
        DING to {
            val b = buf(0.6f)
            for (i in b.indices) { val tt = t(i); b[i] = (sin(2 * PI * 1320 * tt).toFloat() * 0.5f + sin(2 * PI * 1980 * tt).toFloat() * 0.25f) * exp(-tt * 6f) }
            b
        },
        FAIL to {
            val b = buf(0.9f); var phase = 0.0
            for (i in b.indices) { val tt = t(i); val f = if (tt < 0.3f) 440.0 else if (tt < 0.6f) 370.0 else 300.0; phase += (f - 40 * tt) / RATE; b[i] = sin(2 * PI * phase).toFloat() * 0.5f * exp(-(tt % 0.3f) * 5f) }
            b
        },
        WHOOSH to {
            val r = Random(8); val b = buf(0.3f); var lp = 0f
            for (i in b.indices) { val tt = t(i); lp += ((r.nextFloat() * 2 - 1) - lp) * (0.05f + tt); b[i] = lp * 2f * sin(PI * tt / 0.3).toFloat() }
            b
        }
    )

    private fun writeWav(f: File, s: FloatArray) {
        val bb = ByteBuffer.allocate(44 + s.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("RIFF".toByteArray()); bb.putInt(36 + s.size * 2); bb.put("WAVE".toByteArray())
        bb.put("fmt ".toByteArray()); bb.putInt(16); bb.putShort(1); bb.putShort(1)
        bb.putInt(RATE); bb.putInt(RATE * 2); bb.putShort(2); bb.putShort(16)
        bb.put("data".toByteArray()); bb.putInt(s.size * 2)
        s.forEach { bb.putShort((it.coerceIn(-1f, 1f) * 32000).toInt().toShort()) }
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeBytes(bb.array()); tmp.renameTo(f)
    }
}
