# Keep line numbers so crash reports stay readable.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ML Kit starts its scanners by reflection and its own rules don't mention the constructors, which R8 now removes otherwise.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
