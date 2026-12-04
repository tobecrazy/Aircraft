# Consumer rules for :ondeviceai.
#
# LiteRT-LM calls back into its Kotlin classes from native code by name for the
# Gemma engine, and its AAR ships no consumer rules, so the whole tree stays.
# Everything else in this module is reached through direct references.

-keep class com.google.ai.edge.litertlm.** { *; }
