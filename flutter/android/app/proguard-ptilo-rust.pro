# The platform verifier's classes and methods are looked up from Rust through JNI.
-keep class org.rustls.platformverifier.** { *; }
-keep class org.nsh07.pomodoro.di.PtiloAndroidTls {
    native <methods>;
}

# Gobley uses JNA, whose native initIDs resolves fields such as Pointer.peer
# by name even when they have no Java callers.
-keep class com.sun.jna.** { *; }
# Gobley registers generated native methods by name and maps struct fields
# through @Structure.FieldOrder rather than ordinary JVM member references.
-keep class org.ptilo.bindings.rust.** { *; }
# The shared JNA class file has optional window helpers for desktop Java;
# Android never enters that AWT code path.
-dontwarn java.awt.**
