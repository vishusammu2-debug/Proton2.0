# PROTON 2.0 Release R8 / ProGuard Configuration
-repackageclasses 'o'
-allowaccessmodification
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# Strip debug & verbose logs in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Moshi & Retrofit JSON adapters
-keepclassmembers class * {
    @com.squareup.moshi.Json *;
}
-keep @com.squareup.moshi.JsonClass class * { *; }
-keep class com.example.data.market.** { *; }
-keep class com.example.data.marketplace.** { *; }

# Room Entities & Database
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }

# Firebase Auth / Firestore models
-keepclassmembers class com.google.firebase.** { *; }

# Credential Manager / Google Identity Services
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
