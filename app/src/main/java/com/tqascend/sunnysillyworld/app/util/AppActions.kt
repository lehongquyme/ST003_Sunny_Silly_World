package com.tqascend.sunnysillyworld.app.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.tqascend.sunnysillyworld.app.R
import com.tqascend.sunnysillyworld.app.model.Config

/** Rate / Share / Policy (giống menu ST002). */
object AppActions {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("app", Context.MODE_PRIVATE)
    fun isRated(ctx: Context) = prefs(ctx).getBoolean("rated", false)
    fun setRated(ctx: Context) = prefs(ctx).edit().putBoolean("rated", true).apply()

    fun storeUrl(ctx: Context) = "https://play.google.com/store/apps/details?id=${ctx.packageName}"

    /** Mở trang app trên Google Play (app Play Store nếu có, không thì trình duyệt). */
    fun openStore(ctx: Context) {
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            openUrl(ctx, storeUrl(ctx))
        }
    }

    fun share(ctx: Context) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, ctx.getString(R.string.app_name))
            putExtra(Intent.EXTRA_TEXT, ctx.getString(R.string.share_text, storeUrl(ctx)))
        }
        ctx.startActivity(Intent.createChooser(send, ctx.getString(R.string.menu_share)))
    }

    fun openPolicy(ctx: Context) = openUrl(ctx, com.tqascend.sunnysillyworld.app.model.Config.PRIVACY_URL)

    private fun openUrl(ctx: Context, url: String) {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
