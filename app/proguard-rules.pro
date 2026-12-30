# OrbitScan Release Shrinking & R8 Rules

# Keep ML Kit Text Recognition pipeline classes
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**

# Room generated schema / entity safety
-keep class * extends androidx.room.RoomDatabase { *; }

# OkHttp optional TLS platforms
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Strip verbose debug/info logs in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
