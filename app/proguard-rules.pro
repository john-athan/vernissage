# Nothing in this app is reached by reflection, so R8 may shrink all of it.
# Line numbers stay, because a stack trace from a user is the only bug report
# an offline app can produce.
-keepattributes SourceFile,LineNumberTable

# LiteRT-LM calls back into its Kotlin classes from native code and serialises
# messages with Gson by reflection; neither survives renaming.
-keep class com.google.ai.edge.litertlm.** { *; }
-keep class com.google.gson.** { *; }
-dontwarn com.google.ai.edge.litertlm.**

