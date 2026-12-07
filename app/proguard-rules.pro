# Keep kwik/agent15 reflective pieces intact
-dontwarn org.slf4j.**
-keep class tech.kwik.** { *; }
-keep class tech.kwik.agent15.** { *; }
-keep class tech.kwik.qpack.** { *; }
-keepattributes *Annotation*
