# Project-specific R8 / ProGuard rules for Nota Timbang & Buku Besar

# Keep stack trace line numbers (with obfuscated source file name)
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Keep all explicitly @Keep annotated classes and members
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# Keep enums parsed dynamically via Enum.valueOf(String) from JSON or saved route state
-keep enum com.example.voice.VoiceCommandStage { *; }
-keep enum com.example.ui.screens.store.StoreRoute { *; }

# Firebase Firestore data models (serialized/deserialized via reflection)
-keep class com.example.data.model.** { *; }
-keepclassmembers class com.example.data.model.** {
    public <init>(...);
    public <fields>;
    public <methods>;
}

# Moshi KSP-generated adapters & Apps Script / Backup JSON payloads
-keep class com.example.data.AppsScriptPayload { *; }
-keep class com.example.data.AppsScriptPayloadJsonAdapter { *; }
-keep class com.example.data.local.** { *; }
-keep class com.example.util.DriveSyncConfig { *; }
-keepclassmembers class * implements com.squareup.moshi.JsonAdapter {
    public <init>(com.squareup.moshi.Moshi);
}
-keepclassmembers class * {
    @com.squareup.moshi.FromJson <methods>;
    @com.squareup.moshi.ToJson <methods>;
}

# Room Database generated implementations
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Retrofit service interfaces
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
-keep class com.example.data.AppsScriptApi { *; }

# Jetpack Credential Manager & Google Identity Services (including Drive/Sheets OAuth)
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-keep class com.google.android.gms.auth.api.identity.** { *; }
-keep class com.google.android.gms.common.api.Scope { *; }
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }

# Google Play In-App Updates & Play Billing
-keep class com.google.android.play.core.appupdate.** { *; }
-keep class com.google.android.play.core.install.** { *; }
-keep class com.android.billingclient.** { *; }

# Firebase AI Logic & Firebase App Check
-keep class com.google.firebase.ai.** { *; }
-keep class com.google.firebase.appcheck.** { *; }
-keep class com.google.android.recaptcha.** { *; }

# ML Kit Text Recognition (Play Services)
-keep class com.google.mlkit.vision.text.** { *; }

# Safe warnings suppression for optional/compile-only transitive annotations
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
