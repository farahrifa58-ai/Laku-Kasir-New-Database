# Add project specific ProGuard rules here.
# Preserve data model classes & constructors
-keep class com.example.data.model.** { *; }
-keep class com.example.data.remote.** { *; }

# Keep AndroidX Room & CameraX / ML Kit compatibility
-keepclassmembers class * extends androidx.room.RoomDatabase {
    public <methods>;
}
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
