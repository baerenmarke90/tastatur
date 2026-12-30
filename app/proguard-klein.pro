# Für die kleine Testfassung (-Pklein): Unser Code bleibt ganz, damit die Gerätetests an genau dieser Datei laufen können.
-keep class helium314.keyboard.** { *; }
-keep class de.reiswienudel.** { *; }
-keep class tribixbite.** { *; }
-keep class com.android.inputmethod.** { *; }

# Benutzen die Gerätetests aus der App mit
-keep class kotlin.** { *; }
-keep class kotlinx.coroutines.** { *; }
-dontwarn kotlin.**
