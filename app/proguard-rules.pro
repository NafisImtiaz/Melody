# =====================================================================
# Melody Release ProGuard / R8 Full-Mode Rules
# =====================================================================

# Preserve source file names (anonymized) and line numbers for readable crash traces
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,Exceptions,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations
-renamesourcefileattribute SourceFile

# ---------------------------------------------------------------------
# Kotlin & Coroutines
# ---------------------------------------------------------------------
-keep class kotlin.Metadata { *; }
-keepclassmembers class **$WhenMappings {
    <fields>;
}
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
-dontwarn kotlinx.coroutines.**

# ---------------------------------------------------------------------
# App Entry Points & Playback Service
# ---------------------------------------------------------------------
-keep class com.melody.app.MelodyApplication { *; }
-keep class com.melody.app.MainActivity { *; }
-keep class com.melody.app.audio.MelodyPlaybackService { *; }
-keep class com.melody.app.data.scanner.TrackArtworkContentProvider { *; }
-keep class com.melody.app.navigation.** { *; }
-keep class com.melody.app.ui.screens.SettingsCategory { *; }
-keep class com.melody.app.widget.** { *; }

# ---------------------------------------------------------------------
# Hilt / Dagger (R8 Full Mode)
# ---------------------------------------------------------------------
-keep @dagger.hilt.android.HiltAndroidApp class * { *; }
-keep @dagger.hilt.android.AndroidEntryPoint class * { *; }
-keep @dagger.hilt.android.lifecycle.HiltViewModel class * {
    <init>(...);
}
-keepclassmembers class * {
    @javax.inject.Inject <fields>;
    @javax.inject.Inject <init>(...);
}
-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keep class com.melody.app.**_HiltComponents* { *; }
-keep class com.melody.app.**Hilt_* { *; }
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }
-dontwarn dagger.hilt.**

# ---------------------------------------------------------------------
# Room Database, Entities, DAOs & Generated Implementations
# ---------------------------------------------------------------------
-keep class * extends androidx.room.RoomDatabase {
    public <init>();
}
-keep class com.melody.app.data.db.** { *; }
-keep class com.melody.app.data.db.MelodyDatabase* { *; }
-keep class com.melody.app.data.db.*_Impl { *; }
-keep @androidx.room.Database class * { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }
-dontwarn androidx.room.paging.**

# ---------------------------------------------------------------------
# Media3 / ExoPlayer Reflection & Jellyfin FFmpeg JNI Decoder
# ---------------------------------------------------------------------
-keep class * extends androidx.media3.session.MediaLibraryService { *; }
-keep class * extends androidx.media3.session.MediaSessionService { *; }
-keep class * implements androidx.media3.exoplayer.Renderer {
    public <init>(...);
}
-keep class androidx.media3.exoplayer.DefaultRenderersFactory { *; }
-keep class androidx.media3.session.** { *; }
-dontwarn androidx.media3.**

# Preserve Jellyfin FFmpeg renderer (loaded via Class.forName) and JNI signatures
-keep class androidx.media3.decoder.ffmpeg.** { *; }
-keepclassmembers class androidx.media3.decoder.ffmpeg.** {
    native <methods>;
}
-keep class org.jellyfin.media3.decoder.ffmpeg.** { *; }
-keepclassmembers class org.jellyfin.media3.decoder.ffmpeg.** {
    native <methods>;
}
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# ---------------------------------------------------------------------
# Jetpack Compose & Parcelable
# ---------------------------------------------------------------------
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
-dontwarn androidx.compose.**

# ---------------------------------------------------------------------
# TagLib JNI Metadata & Artwork Reader
# ---------------------------------------------------------------------
-keep class com.kyant.taglib.** { *; }

# ---------------------------------------------------------------------
# Direct USB Audio (UAC 2.0) Native Driver
# ---------------------------------------------------------------------
-keep class com.decent.usbaudio.** { *; }

# ---------------------------------------------------------------------
# Coil Image Loading
# ---------------------------------------------------------------------
-keep class * implements coil.decode.Decoder$Factory {
    <init>(...);
}
-keep class * implements coil.fetch.Fetcher$Factory {
    <init>(...);
}
-dontwarn coil.**

# ---------------------------------------------------------------------
# AndroidX DataStore Preferences (Protobuf Lite)
# ---------------------------------------------------------------------
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}
-dontwarn androidx.datastore.**

# ---------------------------------------------------------------------
# Strip verbose/debug/info logs in release; retain Log.w and Log.e
# ---------------------------------------------------------------------
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
