# LiteRT-LM يستدعي الكود الأصلي عبر JNI
-keep class com.google.ai.edge.litertlm.** { *; }
-dontwarn com.google.ai.edge.litertlm.**
# Retrofit يعتمد على التواقيع العامة والتعليقات التوضيحية
-keepattributes Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations, AnnotationDefault
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
-keepclassmembers,allowshrinking,allowobfuscation interface * { @retrofit2.http.* <methods>; }
-keep interface ai.mirsad.CompletionApi { *; }
-dontwarn org.jetbrains.annotations.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
# sherpa-onnx تقرأ حقول الإعدادات بالاسم من JNI
-keep class com.k2fsa.sherpa.onnx.** { *; }
# Tesseract يربط الدوال الأصلية بأسماء الأصناف
-keep class com.googlecode.tesseract.android.** { *; }
