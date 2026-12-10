# Add keep rules for any reflection, serialization, or native host usage here.
# Hilt
-keep class com.anon.privacy.di.** { *; }
-keep @interface dagger.hilt.EntryPoint { *; }
-keep @dagger.hilt.InstallIn interface * { *; }
-keep class androidx.hilt.** { *; }

# MainActivity (native host entry point)
-keep class com.anon.privacy.MainActivity { *; }

# Compose
-keep class androidx.compose.** { *; }
-keepclassmembers class androidx.compose.runtime.** { *; }

# OkHttp
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**

# DataStore / Security Crypto
-keep class androidx.datastore.** { *; }
-keep class androidx.security.crypto.** { *; }

# Google Fonts
-keep class com.google.android.gms.fonts.** { *; }

# Native host: keep the class and all of its methods intact under R8.
# (A bare -keepnames is not enough: R8 could still strip methods it
# believes are unreachable. -keep prevents removal and obfuscation.)
-keep class com.anon.privacy.service.NativeHost { *; }
-keepnames class com.anon.privacy.service.NativeHost { *; }

# Services instantiated by Android from the manifest must survive R8.
-keep class com.anon.privacy.service.DnsFirewallService { *; }
-keep class com.anon.privacy.service.KeylogAccessibilityService { *; }
-keep class com.anon.privacy.service.NotificationDumpService { *; }

# Enums are compared and serialised by name in places; keep their
# standard value lookup members.
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep signatures and annotations some libraries inspect reflectively.
-keepattributes Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
