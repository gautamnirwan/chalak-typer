# Keep Kotlinx Serialization generated serializers and DTOs
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.chalaktyper.ai.**$$serializer { *; }
-keepclassmembers class com.chalaktyper.ai.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.chalaktyper.data.**$$serializer { *; }
-keepclassmembers class com.chalaktyper.data.** {
    *** Companion;
}

# Keep InputMethodService entry point
-keep public class com.chalaktyper.ime.ChalakInputMethodService {
    public <init>();
}
