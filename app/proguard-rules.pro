# ruda release 瘦身 keep 规则：桥 JS 接口靠名字被网页调用，绝不能混淆/删除。

# 所有 @JavascriptInterface 方法名原样保留（NativeBridge / BridgeJs）。
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
# 两个桥类整体保留（网页按 RudaNativeBridge / RudaSignBridge 调用）。
-keep class com.ruda.app.MainActivity$NativeBridge { *; }
-keep class com.ruda.app.nativefeed.SignBridge$BridgeJs { *; }

# Kotlin 元数据与注解（Compose/Miuix/Coil 反射与序列化依赖）。
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions
-keep class kotlin.Metadata { *; }
-keepclassmembers class **$WhenMappings { <fields>; }
-keepclassmembers class kotlin.Metadata { public <methods>; }

# 枚举 / Parcelable 通用保留。
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}

# Coil3/media3 自带 consumer rules 且 AGP 自动保留 ServiceLoader 入口，
# 不整包 keep，否则瘦身失效；只压可选依赖告警。
-dontwarn coil3.**
-dontwarn androidx.media3.**

# OkHttp 可选平台类缺失告警不阻断构建。
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**

# 崩溃日志保留行号便于诊断。
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
