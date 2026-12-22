# R8 full mode is on for release. Retrofit, OkHttp, Hilt and kotlinx.serialization ship consumer rules.
# Keep line numbers so Crashlytics stack traces stay readable after the mapping file is applied.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Crashlytics titles and groups issues by exception type. R8 merges small exception classes together, and
# the mapping file cannot undo a merge, so our own exception types keep their names. Unused ones still go.
-keep,allowshrinking class io.github.darkpandawarrior.threatwatch.** extends java.lang.Throwable

# Debug logging must not ship: tokens, ids and URLs in logcat are readable over adb, or by a log-reading
# app on old Android. R8 removes these calls because they are declared side-effect free. Warnings and
# errors stay.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Left out on purpose: -dontobfuscate, -dontoptimize and blanket "-keep class ** { *; }" rules, so this
# file only adds what is app-specific. Obfuscation is not a security boundary, but it costs nothing and
# raises the price of reading the APK.
