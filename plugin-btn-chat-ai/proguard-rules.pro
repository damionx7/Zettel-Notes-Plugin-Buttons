# Zettel Notes finds this class by name (BasePlugin in the app) and creates it.
-keep class org.eu.thedoc.zettelnotes.buttons.chat.Button { <init>(); }

# Shared with the app, whose copy is the one used at runtime: don't rename or inline it.
-keep class androidx.activity.result.ActivityResult { *; }

# The app's classes win on a name clash, so short names (a, b, ...) would load the app's class.
-dontobfuscate

# com.cjcrafter:openai builds its JSON by reflection (Jackson). Remove with the library.
-keep class com.cjcrafter.openai.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-dontwarn java.beans.**
