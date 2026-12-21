-dontwarn kotlinx.serialization.**
-keepattributes Annotation,InnerClasses
-keep class com.globalsdr.data.protocol.** { *; }
-keep class com.globalsdr.domain.model.** { *; }
-keepclassmembers class com.globalsdr.data.protocol.** {
    *;
}
-keepclassmembers class com.globalsdr.domain.model.** {
    *;
}
-keep class * extends com.globalsdr.data.protocol.SdrConnection { *; }
-keep class com.globalsdr.data.protocol.**$$serializer { *; }
-keepclassmembers class com.globalsdr.data.protocol.**$$serializer {
    *;
}