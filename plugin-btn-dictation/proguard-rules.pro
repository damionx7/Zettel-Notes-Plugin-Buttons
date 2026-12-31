# Keep plugin entry point loaded dynamically by Zettel Notes.
-keep class org.eu.thedoc.zettelnotes.buttons.dictation.Button { *; }

# The native library finds these methods by class and method name.
-keep class org.eu.thedoc.zettelnotes.plugins.tinyasr.TinyAsrNative { *; }
