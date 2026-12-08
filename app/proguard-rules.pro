# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class com.gopinath.onefinger.**$$serializer { *; }
-keep,includedescriptorclasses class com.gopinath.onefinger.**$$serializer { *; }
-keepclasseswithmembers class com.gopinath.onefinger.** { kotlinx.serialization.KSerializer serializer(...); }
# Firestore maps these reflectively
-keep class com.gopinath.onefinger.data.remote.dto.** { *; }
