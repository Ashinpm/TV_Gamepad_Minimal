# Keep ML Kit pose classes
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.** { *; }

# Keep ADB protocol crypto key classes
-keepclassmembers class java.security.interfaces.RSAPrivateCrtKey { *; }
-keepclassmembers class java.security.interfaces.RSAPublicKey { *; }
