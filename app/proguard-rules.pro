# TaxiMeter ProGuard / R8 rules

# Preserve line numbers for crash stack traces while obscuring source filenames.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Strip verbose and debug logging from release builds.
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}

# Keep Room database, entities, and type converters used via reflection/generated code.
-keep class com.happypuppy.taximeter.data.database.TaxiMeterDatabase { *; }
-keep class com.happypuppy.taximeter.data.database.entities.** { *; }
-keep class com.happypuppy.taximeter.data.database.TaxiMeterTypeConverters { *; }
