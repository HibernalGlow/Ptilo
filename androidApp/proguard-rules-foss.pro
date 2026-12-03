# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# Keep line numbers, annotations, and generic signatures for Compose, Koin, and Serialization
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault

# Keep application entry points
-keep class org.nsh07.pomodoro.TomatoApplication { *; }
-keep class org.nsh07.pomodoro.MainActivity { *; }
-keep class org.nsh07.pomodoro.migration.PtiloLegacyMigrationProvider { *; }

# Keep WorkManager Workers and InputMergers instantiated via reflection
-keep class androidx.work.OverwritingInputMerger {
    public <init>();
}
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep Glance ActionCallbacks, AppWidgets, and Quick Settings Tiles
-keep class * implements androidx.glance.appwidget.action.ActionCallback {
    public <init>();
}
-keep class * extends android.appwidget.AppWidgetProvider { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { *; }
-keep class * extends android.service.quicksettings.TileService { *; }

# Keep Room 2 (WorkManager WorkDatabase_Impl) & Room 3 generated database implementations and migrations
-keep class * extends androidx.room.RoomDatabase { void <init>(); }
-keep class * extends androidx.room3.RoomDatabase { *; }
-keep class * extends androidx.room3.migration.Migration { *; }
-keep class * extends androidx.room3.migration.AutoMigrationSpec { *; }
-keep class org.nsh07.pomodoro.data.**_Impl { *; }

# Keep JNI native methods and AI runtimes (ONNX Runtime, NCNN, Llamatik)
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}
-keep class ai.onnxruntime.** { *; }
-keep class ceui.pixiv.ncnn.** { *; }
-keep class com.llamatik.** { *; }

# Keep Mediamp ServiceLoader factories
-keep class * implements org.openani.mediamp.MediampPlayerFactory { *; }
-keep class org.openani.mediamp.** { *; }

# Keep Shaft / Gson / Retrofit wire models
-keep,allowobfuscation class ceui.lisa.models.**
-keep,allowobfuscation class ceui.lisa.model.**
-keep,allowobfuscation class ceui.loxia.**
-keep,allowobfuscation class ceui.pixiv.api.**
-keep,allowobfuscation class ceui.pixiv.shaftapi.**
-keepclassmembers class ceui.lisa.models.** { <fields>; }
-keepclassmembers class ceui.lisa.model.** { <fields>; }
-keepclassmembers class ceui.loxia.** { <fields>; }
-keepclassmembers class ceui.pixiv.api.** { <fields>; }
-keepclassmembers class ceui.pixiv.shaftapi.** { <fields>; }

# Keep kotlinx.serialization serializers and companions for core contracts & domain models
-keepclassmembers class org.ptilo.core.contracts.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class org.ptilo.core.domain.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}

-dontobfuscate
