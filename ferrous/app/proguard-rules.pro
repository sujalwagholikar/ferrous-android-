# Ferrous — ProGuard / R8 rules for release builds.

# Chaquopy bundles its own Python runtime and needs its generated/JNI-bound
# classes preserved — minifying these breaks the Python<->Kotlin bridge at
# runtime with opaque NoSuchMethodError-style failures.
-keep class com.chaquo.python.** { *; }
-dontwarn com.chaquo.python.**

# Media3 / ExoPlayer: keep its public API surface (used reflectively for
# format/codec resolution and MediaSession callbacks in some cases).
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Keep our own model classes' field names stable — they're parsed by name-
# matching methods in JsonParsing.kt against the Python bridge's JSON keys.
-keep class com.sujalwagholikar.ferrous.model.** { *; }

# Coil uses reflection for some decoders.
-dontwarn coil.**
