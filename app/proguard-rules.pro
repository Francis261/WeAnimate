# WeAnimate — R8 / ProGuard keep rules for release builds

# Preserve line numbers and source file info for readable crash reports
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# Keep Firestore & data model classes annotated with @Keep
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers @androidx.annotation.Keep class * { *; }

# Keep CloudSync POJOs used by Firestore CustomClassMapper reflection
-keep class com.example.cloud.CloudProjectRecord { *; }
-keep class com.example.cloud.CloudAssetRecord { *; }
-keep class com.example.cloud.CloudStudioPrefs { *; }

# Keep Firebase Auth / Firestore / App Check / AI Logic classes
-keep class com.google.firebase.firestore.** { *; }
-dontwarn com.google.firebase.firestore.**
-keep class com.google.firebase.auth.** { *; }
-dontwarn com.google.firebase.auth.**
-keep class com.google.firebase.ai.** { *; }
-dontwarn com.google.firebase.ai.**

# Keep Credential Manager & Google Identity Services
-keep class androidx.credentials.** { *; }
-dontwarn androidx.credentials.**
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn com.google.android.libraries.identity.googleid.**

# Keep Room database entities and generated implementations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep class com.example.data.local.** { *; }

# Keep ML Kit Subject Segmentation (optional on-device background removal)
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-keep class com.google.android.gms.internal.mlkit_vision_subject_segment.** { *; }
-dontwarn com.google.android.gms.internal.mlkit_vision_subject_segment.**

# Keep Kotlin coroutines metadata used by reflection
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
