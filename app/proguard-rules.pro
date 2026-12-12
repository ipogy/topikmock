-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <methods>;
}
-keep,includedescriptorclasses class com.topikmock.topik.domain.model.**$$serializer { *; }
-keepclassmembers class com.topikmock.topik.domain.model.** {
    *** Companion;
}
-keepclasseswithmembers class * {
    public kotlinx.serialization.KSerializer serializer(...);
}
-dontwarn okhttp3.**
-dontwarn okio.**
