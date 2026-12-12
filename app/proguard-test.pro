# Only with -PminifyDebug=true. The parity test APK calls the app's own
# classes and the Kotlin standard library through the app, so R8 must keep
# what it reaches; libraries such as Compose are still shrunk as in release.
-keep class com.voltline.vime.** { *; }
-keep class kotlin.** { *; }
-keep class kotlinx.** { *; }
-dontwarn **
