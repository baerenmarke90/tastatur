# Android-Sicherung

Seit Fassung 0.2.6 darf Android die Daten der Tastatur mitsichern. Dazu gehören auch die gelernten Wörter und welche davon aufeinander folgen.

| | Google-Sicherung | Umzug von Handy zu Handy |
|---|---|---|
| Einstellungen, Belegungen, Textersetzungen | ja, nur verschlüsselt | ja |
| Gelernte und gesperrte Wörter, Tippfehler, Anpassung an die Finger | ja, nur verschlüsselt | ja |
| Eigene Schrift, eigenes Bild, eigene Wörterbücher | ja, nur verschlüsselt und solange Platz ist | ja, solange Platz ist |
| Verlauf der Zwischenablage | nie | nie |

- **Verschlüsselt** heißt: mit der Bildschirmsperre. Ohne sie geht nichts zu Google. Das prüft die App selbst (`AndroidBackup.kt`) und zusätzlich Android.
- **Schalter:** „Android-Sicherung“ auf der Hauptseite, ab Werk an. Ausgeschaltet bekommt Android eine leere Datei, die eine frühere Sicherung ersetzen soll.
- **Passwortfelder und private Fenster:** Daraus wird nichts gelernt, also steht auch nichts davon in der Sicherung.
- **Prüfen:** `BackupTest.kt`, `PrivacyTest.kt` und am Emulator `tools/android-sicherung.sh`.

## Für spätere Store- und Datenschutztexte

„Alles bleibt auf deinem Gerät“ stimmt nicht mehr ohne Einschränkung. Richtig ist: Die App hat keinen Zugriff auf das Internet. Android selbst kann
Einstellungen, gelernte Wörter samt ihrer Reihenfolge und Tippfehler in die Sicherung des Handys mitnehmen, zu Google nur verschlüsselt, und das lässt sich ausschalten.
Diese Sicherung gehört auch in die Datenschutzerklärung und in die Angaben zur Datensicherheit bei Google Play.
