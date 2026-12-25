# R8 rules for :safetyplan2 release builds. kotlinx.serialization, Navigation Compose and Compose ship their
# own consumer rules. Add a rule only for code reached by reflection or by name, and say why next to it.

# Keep line numbers for readable crash reports from Play.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
