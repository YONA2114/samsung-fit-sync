# Keep Health Connect records and metadata safe under R8
-keep class androidx.health.connect.** { *; }
-dontwarn androidx.health.connect.**

# Preserve stack trace line numbers for crash diagnostics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
