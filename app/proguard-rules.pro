# Keep Coil 3 ServiceLoader fetchers/decoders even with R8 full mode
-keepclassmembers class * implements coil3.util.FetcherServiceLoaderTarget {
    public <init>();
}
-keepclassmembers class * implements coil3.util.DecoderServiceLoaderTarget {
    public <init>();
}
-keep class coil3.util.FetcherServiceLoaderTarget
-keep class coil3.util.DecoderServiceLoaderTarget

# Room KMP generated implementation & constructor
-keep class com.platter.music.data.local.PlatterDatabase_Impl { *; }
-keep class com.platter.music.data.local.PlatterDatabaseConstructor { *; }

# Keep domain enums used with .entries / .valueOf / prefs serialization
-keepclassmembers class com.platter.music.** extends java.lang.Enum {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# OkHttp / Okio / kotlinx optional JVM references
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn java.lang.invoke.StringConcatFactory
