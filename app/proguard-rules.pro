# sherpa-onnx: the Kotlin API classes are bound to native code via JNI. The native
# library looks up classes, constructors, fields and methods by name, so keep them all.
-keep class com.k2fsa.sherpa.onnx.** { *; }
-keepclasseswithmembernames class * { native <methods>; }

# commons-compress references many optional compression/crypto libraries we do not ship.
-dontwarn org.apache.commons.compress.**
-dontwarn org.tukaani.xz.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.brotli.dec.**
-dontwarn com.github.benmanes.caffeine.**
-dontwarn org.objectweb.asm.**
-dontwarn javax.annotation.**

# Accessibility service config and services are referenced from the manifest (kept by AAPT rules).
