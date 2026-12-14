# Full-mode R8 needs signatures for Gson TypeToken and generic model fields.
# Gson 2.11 also supplies its own consumer rules; do not disable app optimization.
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# These unannotated models are JSON wire/cache contracts shared with 1.8.100.
# Keep only their identity, constructors and fields; other app code stays optimizable.
-keep,allowoptimization class tiome.denismedia.com.data.NativeProfile
-keepclassmembers class tiome.denismedia.com.data.NativeProfile { <fields>; <init>(...); }
-keep,allowoptimization class tiome.denismedia.com.data.NativeLocation
-keepclassmembers class tiome.denismedia.com.data.NativeLocation { <fields>; <init>(...); }
-keep,allowoptimization class tiome.denismedia.com.data.NativeStory
-keepclassmembers class tiome.denismedia.com.data.NativeStory { <fields>; <init>(...); }
-keep,allowoptimization class tiome.denismedia.com.data.NativeChatMessage
-keepclassmembers class tiome.denismedia.com.data.NativeChatMessage { <fields>; <init>(...); }
-keep,allowoptimization class tiome.denismedia.com.data.NativeChatSummary
-keepclassmembers class tiome.denismedia.com.data.NativeChatSummary { <fields>; <init>(...); }
-keep,allowoptimization class tiome.denismedia.com.data.NativeBlock
-keepclassmembers class tiome.denismedia.com.data.NativeBlock { <fields>; <init>(...); }
-keep,allowoptimization class tiome.denismedia.com.data.NativeInteractions
-keepclassmembers class tiome.denismedia.com.data.NativeInteractions { <fields>; <init>(...); }
-keep,allowoptimization class tiome.denismedia.com.data.NativeHiddenChat
-keepclassmembers class tiome.denismedia.com.data.NativeHiddenChat { <fields>; <init>(...); }
-keep,allowoptimization class tiome.denismedia.com.data.NativeFeedPost
-keepclassmembers class tiome.denismedia.com.data.NativeFeedPost { <fields>; <init>(...); }
-keep,allowoptimization class tiome.denismedia.com.data.NativeFeedUpload
-keepclassmembers class tiome.denismedia.com.data.NativeFeedUpload { <fields>; <init>(...); }
-keep,allowoptimization class tiome.denismedia.com.NativeTranslationSettings
-keepclassmembers class tiome.denismedia.com.NativeTranslationSettings { <fields>; <init>(...); }
-keep,allowoptimization class tiome.denismedia.com.NativeMessageTranslation
-keepclassmembers class tiome.denismedia.com.NativeMessageTranslation { <fields>; <init>(...); }
-keep enum tiome.denismedia.com.NativeTranslationDisplay { *; }

# This WebRTC AAR contains JNI entry points but no packaged consumer rules.
# Native callbacks resolve Java class/method names; retaining this dependency
# prevents R8 from breaking calls without keeping the rest of Tiome.
-keep class org.webrtc.** { *; }
# WebRTC 144 also initializes through this separate JNI Zero package.
# JNI_OnLoad resolves org.jni_zero.JniInit by name before creating the factory.
-keep class org.jni_zero.** { *; }

# Android's instrumentation runner shares this tiny public tracing API with the
# optimized target APK; keep the boundary so release verification can start.
-keep class androidx.tracing.** { *; }

# This APK is an instrumented optimization experiment. The runner's external
# Kotlin/Gson callers need a stable shared public ABI (facades otherwise vanish
# after inlining). Method bodies and Tiome application code can still optimize.
-keep,allowoptimization class kotlin.** { public protected *; }
-keep,allowoptimization class com.google.gson.** { public protected *; }

# Stable, tiny Premium quota/price ABI shared by the release contract runner.
# Do not retain unrelated screens, controllers or the whole application.
-keep class tiome.denismedia.com.data.NativeDailyUsage { *; }
-keep class tiome.denismedia.com.data.NativeDailyUsage$Companion { *; }
-keep enum tiome.denismedia.com.data.NativeDailyFeature { *; }
-keep class tiome.denismedia.com.data.NativeDailyFeature$Companion { *; }
-keep class tiome.denismedia.com.NativePremiumPlan { *; }
-keep class tiome.denismedia.com.NativePremiumPlanKt { *; }
