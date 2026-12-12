# kotlinx.serialization: keep the generated serializers of the app's own classes
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class com.athathin.plandeck.** {
    *** Companion;
}
-keepclasseswithmembers class com.athathin.plandeck.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
