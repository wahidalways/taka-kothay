# R8 rules for the release build. Empty until a library or reflection needs one.

# The request to GitHub stays in its own class. Shrinking moved it into a library's, where networkScan can't tell whose it is (Q1).
-keepclassmembers,allowobfuscation class io.github.wahidalways.takakothay.updates.Updates { java.lang.String ask(); }
