# Shizuku's legacy process bridge is invoked reflectively (ShizukuShell.newProcess).
-keep class rikka.shizuku.** { *; }

# DataStore documents and navigation routes are kotlinx.serialization classes;
# keep their generated serializers.
-keepclassmembers @kotlinx.serialization.Serializable class com.c0d3h01.androidtweaker.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.c0d3h01.androidtweaker.**$$serializer { *; }
