# Keep kotlinx.serialization generated serializers for the net protocol.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**

-keepclassmembers class com.erenkang.gametable.core.** {
    *** Companion;
}
-keepclasseswithmembers class com.erenkang.gametable.core.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.erenkang.gametable.core.**$$serializer { *; }
