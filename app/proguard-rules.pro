# Hilt, Room, kotlinx.serialization and Compose ship their own consumer rules.
# Keep the generated serializers of our own @Serializable types (navigation routes, sync, storage).
-keepattributes *Annotation*, InnerClasses
-if @kotlinx.serialization.Serializable class io.github.nyavotiana23.chessassets.**
-keepclassmembers class <1> {
    static <1>$Companion Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class * extends androidx.room.RoomDatabase { <init>(); }

# Debug logs are stripped from release builds.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
