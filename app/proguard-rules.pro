# Proguard rules for MaskSafe
-keepattributes *Annotation*
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}
