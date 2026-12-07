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

# The skill API is an extension point (a new skill is a new implementation plus a
# registry line) and the release acceptance test drives it by name. Keeping the
# public surface also keeps the schema names stable between builds.
-keep public class com.young.ondeviceai.skill.** { public *; }
# Same reason for the pieces the release tool-call test constructs directly.
-keep public class com.young.ondeviceai.utils.GemmaOnDeviceReader { public *; }
-keep public class com.young.ondeviceai.utils.ChatToolset { *; }
-keep public class com.young.ondeviceai.data.ChatConfig { *; }
