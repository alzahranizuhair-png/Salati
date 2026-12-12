# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.salati.app.**$$serializer { *; }
-keepclassmembers class com.salati.app.** { *** Companion; }
-keepclasseswithmembers class com.salati.app.** { kotlinx.serialization.KSerializer serializer(...); }

# Vosk / JNA (native speech recognition)
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keep class org.vosk.** { *; }
-dontwarn java.awt.**
-dontwarn com.sun.jna.**
