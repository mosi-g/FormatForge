# FFmpegKit loads its classes (and smart-exception) reflectively/native-side;
# never rename or strip them, even if minification is enabled later.
-keep class com.arthenica.ffmpegkit.** { *; }
-keep class com.arthenica.smartexception.** { *; }
-dontwarn com.arthenica.ffmpegkit.**
-dontwarn com.arthenica.smartexception.**
