# Consumer rules for :ondeviceai.
#
# LiteRT-LM calls back into its Kotlin classes from native code by name for the
# Gemma engine, and its AAR ships no consumer rules, so the whole tree stays.
# Everything else in this module is reached through direct references.

-keep class com.google.ai.edge.litertlm.** { *; }

# Chat skill tools are reached by reflection: LiteRT-LM builds the tool schema
# from @Tool / @ToolParam and the Kotlin parameter names. Obfuscating or merging
# the implementation would change (or erase) the names the model is asked to
# fill, so every ToolSet implementation stays intact — and so do annotations and
# Kotlin metadata.
-keep class * implements com.google.ai.edge.litertlm.ToolSet { *; }
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault,kotlin.Metadata,Signature
