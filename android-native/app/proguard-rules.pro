# Ashgan Haram — R8 rules for the preview/release build.
# MapLibre loads classes from native code (JNI); keep the whole SDK to be safe.
-keep class org.maplibre.** { *; }
-dontwarn org.maplibre.**
-keep class com.mapbox.** { *; }
-dontwarn com.mapbox.**
# Room entities/DAOs are generated; keep our data classes stable for reflection-free Room.
-keep class ir.ashganharam.app.mesh.** { *; }
# Tink: only subtle primitives are used; it references optional classes.
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn com.google.api.client.**
-dontwarn org.joda.time.**
-keep class com.google.crypto.tink.subtle.X25519 { *; }
