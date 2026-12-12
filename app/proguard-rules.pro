# Room and SQLCipher
-keep class net.zetetic.database.** { *; }
-keep class androidx.sqlite.db.** { *; }

# Play Billing ships its own consumer keep rules, and PurchaseVerifier is called directly,
# so neither needs a rule here: R8 may shrink and rename both.

# Core domain enums are stored by name (Room converters, preferences). Keep only what a
# name lookup needs; the rest of core is shrunk and renamed like app code.
-keepclassmembers enum com.squeeze.core.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# On-device models. MediaPipe and ONNX Runtime call into Java from native code, and
# MediaPipe's task options are protobuf messages built by reflection; R8 cannot see either
# use and would strip or rename them, which crashes the scan only in release builds.
-keep class com.google.mediapipe.** { *; }
-keep class com.google.protobuf.** { *; }
-keep class ai.onnxruntime.** { *; }
-dontwarn com.google.mediapipe.**
-dontwarn com.google.protobuf.**
# MediaPipe logs through Flogger, which finds its backend by class name at start up. R8
# strips that unseen backend, the scanner then throws while loading, and every photo in a
# Play build fails with "could not be separated" while debug builds scan fine.
-keep class com.google.common.flogger.** { *; }
-dontwarn com.google.common.flogger.**

# Sign in with Google: the credential type is resolved by class name at runtime.
-keep class com.google.android.libraries.identity.googleid.** { *; }
-keep class androidx.credentials.playservices.** { *; }

# Annotation-only references from Tink and Guava-style libraries.
-dontwarn com.google.android.gms.common.annotation.NoNullnessRewrite
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn com.google.api.client.**
-dontwarn org.joda.time.**

# Compile-time annotation-processing types (javax.lang.model, javapoet, AutoValue) that
# some libraries reference but never touch on Android.
-dontwarn javax.lang.model.**
-dontwarn javax.annotation.processing.**
-dontwarn javax.tools.**
-dontwarn com.squareup.javapoet.**
-dontwarn com.google.auto.value.**
-dontwarn com.google.auto.service.**
-dontwarn autovalue.shaded.**
