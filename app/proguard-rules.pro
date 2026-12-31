# ── Chung ────────────────────────────────────────────────────────────────────
# Hilt, Room, Compose, Lifecycle đã kèm consumer rules; ở đây chỉ thêm phần còn thiếu (giống ST002).
-keepattributes *Annotation*
-keepattributes Signature
-keepattributes AnnotationDefault,RuntimeVisibleAnnotations,InnerClasses,EnclosingMethod

# Giữ tên file + số dòng để log crash đọc được
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keep public class * extends java.lang.Exception

# Resource R
-keep class *.R
-keepclasseswithmembers class **.R$* {
    public static <fields>;
}

# ── Quảng cáo (giống ST002) ──────────────────────────────────────────────────
# Adsmod (com.leking.ads) đã tự kèm rule giữ toàn bộ class của nó.
-keep class com.leking.ads.** { *; }
-dontwarn com.leking.ads.**
-keep public class com.google.android.gms.** { public protected *; }
# Adapter mediation được AdMob nạp theo tên class
-keep class com.google.ads.mediation.** { *; }
-dontwarn com.google.ads.mediation.**
-dontwarn com.facebook.**
-dontwarn com.applovin.**
-dontwarn com.ironsource.**
-dontwarn com.unity3d.**
-dontwarn com.mbridge.**
-dontwarn com.bytedance.**

# ── Hilt ─────────────────────────────────────────────────────────────────────
-keep class dagger.hilt.** { *; }
-keep class * implements dagger.hilt.internal.GeneratedComponent { *; }
-dontwarn dagger.hilt.**

# ── Room ─────────────────────────────────────────────────────────────────────
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }

# ── Coroutines ───────────────────────────────────────────────────────────────
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
-dontwarn kotlinx.coroutines.debug.**

# ── Thành phần của app ───────────────────────────────────────────────────────
# Giữ tên Activity để log/AdMob hiển thị đúng tên màn
-keep class * extends com.tqascend.sunnysillyworld.app.ui.base.BaseActivity
# Receiver báo thức nhắc giờ chơi (khai báo trong manifest)
-keep class com.tqascend.sunnysillyworld.app.util.ReminderReceiver
-keep class com.tqascend.sunnysillyworld.app.util.ReminderBootReceiver
# Model JSON bảng xếp hạng (đọc bằng org.json, giữ tên trường cho chắc)
-keep class com.tqascend.sunnysillyworld.app.data.LeaderEntry { *; }

# ── Đăng nhập Google (Credential Manager) ────────────────────────────────────
# Credential Manager nạp provider Play Services theo tên class lúc chạy → R8 không thấy, phải giữ.
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn com.google.android.libraries.identity.googleid.**

# ── Firebase ─────────────────────────────────────────────────────────────────
# App chỉ đọc/ghi RTDB bằng Map + kiểu cơ bản (không ánh xạ POJO) nên không cần giữ model.
# Crashlytics: mapping được plugin tự tải lên; giữ tên exception để báo cáo dễ đọc.
-keepnames class * extends java.lang.Throwable
