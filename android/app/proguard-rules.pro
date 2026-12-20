# Keep modern LibXposed module entry point
-keep public class * extends io.github.libxposed.api.XposedModule {
    public <init>();
    public void on*(...);
    public boolean on*(...);
}

# Keep LibXposed Service provider
-keep class io.github.libxposed.service.XposedProvider { *; }
-keep class io.github.libxposed.service.XposedServiceHelper { *; }

# Keep internal xposed classes and reflection targets untouched
-keep class com.aura.aod.xposed.** { *; }
-keep class com.aura.aod.shared.** { *; }

# Don't warn on compileOnly LibXposed API references
-dontwarn io.github.libxposed.api.**
