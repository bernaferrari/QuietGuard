# Add project specific ProGuard rules here.
# By default, the flags in this file are appended to flags specified
# in /home/marcel/Android/Sdk/tools/proguard/proguard-android.txt
# You can edit the include path and order by changing the proguardFiles
# directive in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# Add any project specific keep options here:

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

#Line numbers
-renamesourcefileattribute SourceFile
-keepattributes SourceFile,LineNumberTable

#NetGuard
-keepnames class com.bernaferrari.quietguard.** { *; }

# AppFunctions platform extensions are provided by the OS on Android 16+.
-dontwarn com.android.extensions.appfunctions.**

# Compose Multiplatform resources (instrumented-test helper; not on release classpath).
-dontwarn androidx.test.platform.app.InstrumentationRegistry

#JNI
-keep class com.sun.jna.** { *; }
# UniFFI callbacks and structures are inspected by JNA through reflection.
-keep class com.bernaferrari.quietguard.netguard.** { *; }
# JNA also contains optional desktop AWT integration, unavailable on Android.
-dontwarn java.awt.**
-keepclasseswithmembernames class * {
    native <methods>;
}

#AndroidX

-keepclassmembers class * implements android.os.Parcelable { static ** CREATOR; }



# Optional WindowManager extension/sidecar APIs are loaded reflectively.
-dontwarn androidx.window.extensions.WindowExtensions
-dontwarn androidx.window.extensions.WindowExtensionsProvider
-dontwarn androidx.window.extensions.area.ExtensionWindowAreaPresentation
-dontwarn androidx.window.extensions.core.util.function.Consumer
-dontwarn androidx.window.extensions.core.util.function.Function
-dontwarn androidx.window.extensions.core.util.function.Predicate
-dontwarn androidx.window.extensions.layout.DisplayFeature
-dontwarn androidx.window.extensions.layout.FoldingFeature
-dontwarn androidx.window.extensions.layout.WindowLayoutComponent
-dontwarn androidx.window.extensions.layout.WindowLayoutInfo
-dontwarn androidx.window.sidecar.SidecarDeviceState
-dontwarn androidx.window.sidecar.SidecarDisplayFeature
-dontwarn androidx.window.sidecar.SidecarInterface$SidecarCallback
-dontwarn androidx.window.sidecar.SidecarInterface
-dontwarn androidx.window.sidecar.SidecarProvider
-dontwarn androidx.window.sidecar.SidecarWindowLayoutInfo

# Keep app diagnostics, including exceptions with network metadata, out of production Logcat.
-maximumremovedandroidloglevel 6 class com.bernaferrari.quietguard.** { *; }
