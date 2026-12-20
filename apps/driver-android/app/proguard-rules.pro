# kotlinx.serialization keep rules (DTOs in core/data/remote).
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.ddi.platform.**$$serializer { *; }
-keepclasseswithmembers class com.ddi.platform.** {
    kotlinx.serialization.KSerializer serializer(...);
}
# Retrofit interfaces.
-keep,allowobfuscation,allowshrinking interface com.ddi.platform.core.data.remote.** {
    @retrofit2.http.* <methods>;
}
