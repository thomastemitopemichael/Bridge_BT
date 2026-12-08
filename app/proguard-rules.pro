# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class com.mikedev.bridgebt.** {
    *** Companion;
}
-keepclasseswithmembers class com.mikedev.bridgebt.** {
    kotlinx.serialization.KSerializer serializer(...);
}
