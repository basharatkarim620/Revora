# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Preserve line numbers and generic signatures (required for kotlinx.serialization & stack traces)
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

# Kotlinx Serialization (used across Supabase Postgrest, Auth, Realtime, Storage & DTOs)
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keepattributes kotlinx.serialization.Serializable
-keep,includedescriptorclasses class com.example.data.remote.dto.**$$serializer { *; }
-keep,includedescriptorclasses class com.example.util.**$$serializer { *; }
-keep,includedescriptorclasses class com.example.data.remote.storage.**$$serializer { *; }
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keep @kotlinx.serialization.Serializable class com.example.** { *; }
-keepclassmembers class com.example.data.remote.dto.** {
    *** Companion;
}
-keepclassmembers class com.example.util.** {
    *** Companion;
}
-keepclassmembers class com.example.data.remote.storage.** {
    *** Companion;
}

# Room Database & Entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class com.example.data.local.** { *; }

# Credential Manager & Google Identity
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# Firebase Messaging Service
-keep class com.example.service.RevoraFirebaseMessagingService { *; }

# Ktor / OkHttp / SLF4J optional logging suppressions
-dontwarn org.slf4j.**
-dontwarn io.ktor.**
-dontwarn okhttp3.**
-dontwarn kotlinx.atomicfu.**
-dontwarn javax.naming.**
-dontwarn java.lang.instrument.**

