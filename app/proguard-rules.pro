# So that a problem report says where in the source it went wrong.
-keepattributes SourceFile,LineNumberTable
# There is nothing to hide: the source is public. A problem report is worth more with the real names in it.
-dontobfuscate

# ML Kit starts its scanners by reflection and its own rules don't mention the constructors, which R8 now removes otherwise.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
