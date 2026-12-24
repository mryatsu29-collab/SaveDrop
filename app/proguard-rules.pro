# SaveDrop does not use reflection-based model serialization. Keep source and
# line metadata so production crash reports remain actionable after R8.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
