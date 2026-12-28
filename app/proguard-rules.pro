# PortTriggerMY ProGuard / R8 Rules
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Kekalkan kelas protokol ADB dalaman
-keep class com.muzrc.porttriggermy.core.adb.** { *; }
