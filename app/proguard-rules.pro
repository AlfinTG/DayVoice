# Keep kotlinx.serialization generated serializers (used by export/backup).
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.dayvoice.**$$serializer { *; }
-dontwarn org.bouncycastle.**
-dontwarn net.zetetic.**
