# Keep Xposed entry points
-keep class de.robv.android.xposed.** { *; }
-keep class * implements de.robv.android.xposed.IXposedHookLoadPackage { *; }
-keep class * implements de.robv.android.xposed.IXposedHookInitPackageResources { *; }
-keep class * implements de.robv.android.xposed.IXposedHookZygoteInit { *; }

# Keep all Xposed module classes
-keep class io.github.hypertoolspro.xposed.** { *; }

# Hook 管理按运行时简单类名识别 BaseHook 子类；宠物 Hook 位于 pet 包，单独保留名称。
-keep class io.github.hypertoolspro.pet.CatIslandHook { *; }
-keep class io.github.hypertoolspro.pet.PetWidgetProvider { *; }
-keep class io.github.hypertoolspro.pet.PetWidgetWeatherReceiver { *; }
-keep class io.github.hypertoolspro.xposed.hook.AssistantWidgetHook { *; }

# libxposed reads this entry point from META-INF/xposed/java_init.list.
-keep class io.github.hypertoolspro.xposed.HyperToolsModule { *; }

# ScreenRecorderControlClient binds this service by the fixed class-name string in
# ScreenRecorderContract. Keep the complete IPC contract stable so the optimized
# manifest and the target recorder process always agree on the component name.
-keep class io.github.hypertoolspro.screenrecorder.ScreenRecorderControlService { *; }
-keep class io.github.hypertoolspro.screenrecorder.ScreenRecorderContract { *; }
-keep class io.github.hypertoolspro.screenrecorder.RecorderSnapshot { *; }

# Preserve metadata used by Kotlin/Compose and libxposed callback discovery.
-keepattributes RuntimeVisibleAnnotations,RuntimeInvisibleAnnotations,AnnotationDefault,Signature,InnerClasses,EnclosingMethod

# Legacy status-bar / gesture-bar engine merged from "状态栏与手势栏".
-keep class com.dsh.pillmaster.** { *; }
-keep class com.cyzah.circular.** { *; }
-keep class com.hyperlyric.** { *; }
-dontwarn com.cyzah.circular.**
-dontwarn com.hyperlyric.**
