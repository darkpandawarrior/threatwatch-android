# R8 full mode is on for release. Retrofit, OkHttp, Hilt and kotlinx.serialization ship consumer rules.
# Keep line numbers so Crashlytics stack traces stay readable after the mapping file is applied.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Crashlytics titles and groups issues by exception type. R8 merges small exception classes together, and
# the mapping file cannot undo a merge, so our own exception types keep their names. Unused ones still go.
-keep,allowshrinking class io.github.darkpandawarrior.threatwatch.** extends java.lang.Throwable

# Release hygiene: debug logging must not survive into a shipped build, where it would otherwise be a
# side channel (tokens, ids and URLs reach logcat on any device with adb or a log-reading app on old
# Android). R8 deletes these calls, and the argument construction with them, because they are declared
# side-effect free. Warnings and errors stay: they are the signal Crashlytics breadcrumbs need.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Deliberately absent: -dontobfuscate, -dontoptimize and blanket "-keep class ** { *; }" rules. Library
# keep rules ship with Retrofit, OkHttp, Hilt and kotlinx.serialization (consumer rules), so this file
# only adds what is app-specific. Obfuscation is not a security boundary, but it costs nothing and
# raises the price of reading the APK.
