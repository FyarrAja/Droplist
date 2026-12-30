-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# Preserve kotlinx.serialization models, companions, and generated serializers.
-keepclassmembers class com.dropfast.android.model.** { *; }
-keep class com.dropfast.android.model.**$$serializer { *; }
-keepclassmembers class kotlinx.serialization.json.** { *; }
-dontwarn kotlinx.serialization.**

# Preserve Android entry points and Media3 session service.
-keep class com.dropfast.android.DropfastApp { *; }
-keep class com.dropfast.android.MainActivity { *; }
-keep class com.dropfast.android.audio.DropfastPlaybackService { *; }
-keep class com.dropfast.android.audio.DropfastDspProcessor { *; }

# Keep Media3 / OkHttp / Coil / Haze / AdMob reflection targets safe.
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**
-dontwarn androidx.media3.**
-keepclassmembers class * extends androidx.media3.common.AudioProcessor { *; }
-keep class com.google.android.gms.ads.** { *; }
-dontwarn com.google.android.gms.ads.**
