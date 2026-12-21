# PdfBox-Android keep rules (prevents R8 from breaking PDF parsing/encryption/fonts)
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-keep class com.tom_roush.harmony.** { *; }
-keep class org.spongycastle.** { *; }
-keep class org.bouncycastle.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.tom_roush.fontbox.**
-dontwarn org.spongycastle.**
-dontwarn org.bouncycastle.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**

# CameraX keep rules
-keep class androidx.camera.** { *; }

# Keep Kotlin metadata for Compose/Coroutines reflection checks
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
