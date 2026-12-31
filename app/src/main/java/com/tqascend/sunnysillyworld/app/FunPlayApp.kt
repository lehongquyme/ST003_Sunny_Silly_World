package com.tqascend.sunnysillyworld.app

import android.app.Activity
import com.leking.ads.util.AdsApplication
import com.leking.ads.util.AppOpenManager
import com.tqascend.sunnysillyworld.app.ui.onboarding.splash.SplashActivity
import android.os.Bundle
import com.tqascend.sunnysillyworld.app.util.Reminder
import com.tqascend.sunnysillyworld.app.util.Sfx
import com.tqascend.sunnysillyworld.app.util.Str
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class FunPlayApp : AdsApplication() {
    override fun onCreate() {
        super.onCreate()
        Str.app = this
        // đọc trạng thái Super NoAds trước khi màn nào hiện quảng cáo
        com.tqascend.sunnysillyworld.app.util.TrustedTime.init(this)   // giờ theo server: chống chỉnh giờ máy
        com.tqascend.sunnysillyworld.app.util.NoAds.init(this)
        Sfx.init(this)
        Reminder.createChannel(this)
        Reminder.scheduleNext(this)
        // Không hiện quảng cáo mở app (resume) đè lên Splash, vì Splash đã có inter riêng (giống ST002)
        AppOpenManager.getInstance().disableAppResumeWithActivity(SplashActivity::class.java)
        // đếm số màn đang hiển thị để biết người dùng có đang ở trong app không
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(a: Activity) { started++ ; inForeground = started > 0 }
            override fun onActivityStopped(a: Activity) { started = maxOf(0, started - 1); inForeground = started > 0 }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
    }

    override fun enableAdsResume(): Boolean = true
    override fun getListTestDeviceId(): MutableList<String>? = null
    override fun getResumeAdId(): String = getString(R.string.open_resume)
    override fun buildDebug(): Boolean = false

    companion object {
        private var started = 0
        @Volatile var inForeground = false
            private set
    }
}
