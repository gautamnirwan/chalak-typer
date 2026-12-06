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
-keep,includedescriptorclasses class com.chalaktyper.dictionary.**$$serializer { *; }
-keepclassmembers class com.chalaktyper.dictionary.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.chalaktyper.clipboard.**$$serializer { *; }
-keepclassmembers class com.chalaktyper.clipboard.** {
    *** Companion;
}

# Keep Android entry points and ViewModel
-keep public class com.chalaktyper.ChalakApplication {
    public <init>();
}
-keep public class com.chalaktyper.ime.ChalakInputMethodService {
    public <init>();
}
-keep public class com.chalaktyper.ime.ScreenContextAccessibilityService {
    public <init>();
}
-keep public class com.chalaktyper.ui.MainViewModel {
    public <init>(android.app.Application);
}
