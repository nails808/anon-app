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

# Keep names for native host reflection (MethodChannel)
-keepnames class com.anon.privacy.service.NativeHost { *; }
