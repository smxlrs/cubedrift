# CameraX / Compose safe defaults
-dontwarn androidx.camera.**

# Tighter DEX layout & method inlining for release slimming
-repackageclasses 'o'
-allowaccessmodification

# Strip verbose/debug/info logs in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Strip Kotlin null-check parameter-name strings in release builds
-assumenosideeffects class kotlin.jvm.internal.Intrinsics {
    public static void checkNotNullParameter(java.lang.Object, java.lang.String);
    public static void checkNotNullExpressionValue(java.lang.Object, java.lang.String);
    public static void checkExpressionValueIsNotNull(java.lang.Object, java.lang.String);
}
