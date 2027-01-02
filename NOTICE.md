# Herkunft und Änderungen

Diese App beruht auf **HeliBoard** und steht wie die Vorlage unter der **GNU General Public License, Version 3** ([LICENSE](LICENSE)). Teile der Vorlage stammen aus der Tastatur von Android
und stehen unter der **Apache License 2.0** ([LICENSE-Apache-2.0](LICENSE-Apache-2.0)). Welche Datei was ist, steht in ihrem Kopf (`SPDX-License-Identifier`).

| | |
|---|---|
| Vorlage | https://github.com/HeliBorg/HeliBoard |
| Ausgangspunkt | Fassung 4.2, Commit `0c60dffb03a4e2e7a37cb82210f5299f93c03979` vom 12.10.2026 |
| Lizenz geprüft | 29.12.2026 am genannten Commit: `LICENSE` (GPL 3), `LICENSE-Apache-2.0`, `LICENSE-CC-BY-SA-4.0`. Vermerke in den Dateien: `GPL-3.0-only`, `Apache-2.0`, beide zusammen, dazu zweimal MIT (Muster für Emojis, Khipro) |
| Urheber der Vorlage | HeliBorg und alle, die in deren Git-Historie stehen; davor OpenBoard, Android Open Source Project, LineageOS, Simple Keyboard, Indic Keyboard, FlorisBoard. Ihre Historie steht im Repo der Vorlage |
| Gewährleistung | keine, siehe Abschnitte 15 und 16 der GPL |

Diese App ist nicht von den Machern von HeliBoard und wird von ihnen nicht unterstützt. Name, Logo und Verweise von HeliBoard sind aus der App entfernt, genannt wird es nur als Herkunft.
Das Logo der Vorlage (CC BY-SA 4.0) ist nicht enthalten, die Lizenzdatei bleibt der Vollständigkeit halber liegen.

## Was geändert ist

**29.12.2026, Fassung 0.1.0 (Entwurf)**

- **Name:** eigener Name, Kennung `de.reiswienudel.tastatur`, eigenes vorläufiges Symbol, eigener Name des Dienstes (`KeyboardService`). Der Code der Vorlage behält innen seine Paketnamen.
- **Vertrauen:** entfernt sind der Start beim Booten, das Sammeln und Verschicken von Wischdaten, Absturzberichte und das
  Speichern des Protokolls. `Log.kt` schreibt keine Texte mehr. Keine Sicherung in die Cloud (seit dem 30.12.2026 nur verschlüsselt und abschaltbar, siehe unten). In Passwortfeldern wird keine Taste vergrößert,
  getippte Zeichen leuchten nicht auf, Android schwärzt die Tastatur in Aufnahmen, und ein Schloss zeigt es an.
  Abgelaufene Einträge der Zwischenablage verschwinden auch beim Öffnen und Schließen der Tastatur.
- **Wörterbücher:** Eine Prüfsumme schützt die gelernten Wörter vor Abstürzen durch beschädigte Dateien. Entpackt wird erst neben das Ziel. Entfernte Wörter bleiben nicht mehr in der Datei stehen (eine Zeile in `dynamic_pt_gc_event_listeners.cpp`).
- **Nur das gewählte Wort:** HeliBoard gibt der App mit jedem Wort auch die nicht gewählten Vorschläge mit. Hier bekommt das Feld nur das Wort.
- **Sicherung in eine Datei:** Eine Sicherung wird erst ganz gelesen und dann getauscht. Scheitert etwas, bleibt alles, wie es war. Der Hinweis nennt, was in der Datei steht.
- **Wischen:** Die geschlossene Bibliothek von Google wird weder mitgeliefert noch geladen, der Weg zum Nachladen ist entfernt.
- **Voreinstellungen:** Verlauf und Vorschläge aus der Zwischenablage aus, Tasten mit Fläche, Vibrieren an.
- **Tastaturform:** eine Auswahl für ganz, geteilt, links, rechts und schwebend (`KeyboardShape.kt`), in der Leiste und beim Halten von Eingabetaste und Komma.
- **Gelernte Wörter:** eigene Seite zum Ansehen und Vergessen in `LearnedWords.kt` und `LearnedWordsScreen.kt`, dazu zwei Methoden in `ExpandableBinaryDictionary.java`.
- **Emojis zu Wörtern:** `EmojiWords.kt` statt der Emoji-Wörterbücher der Vorlage, für Vorschläge, Suche und Namen.
- **Wörterbuch Deutsch:** das neuere aus dem Archiv von HeliBoard (2023) statt des alten von Android (2014).
- **Kontakte:** ab Werk aus. Gelesen werden nur Namen, sie werden nicht gelernt und nicht gesichert und verschwinden beim Ausschalten (`ContactsBinaryDictionary.java`, stark gekürzt).
- **Textersetzung:** neu, in `InputLogic.java` eingehängt, Liste und Seite in `Replacements.kt` und `ReplacementsScreen.kt`.
- **Gedrückt halten:** Der Hinweis auf der Taste zeigt das Zeichen, das Halten und Loslassen schreibt. „e“ hat auch das Eurozeichen. Das ß liegt auf dem „s“ und hat keine eigene Taste mehr. Liste in `docs/gedrueckt-halten.md`.
- **Faltbare Geräte:** Aufgeklappt ist die Tastatur ab Werk geteilt, zugeklappt ganz. Sie wechselt beim Falten sofort, ohne auf das nächste Textfeld zu warten.
- **Sprachen:** angeboten werden Deutsch und Englisch. Andere Wörterbücher und Übersetzungen sind entfernt.
- **Aussehen:** eigene Farben, Ecken, Zeilen, Seitenwechsel und Einrichtung, gebaut aus Material 3 und den Werten in `Look.kt`.
- **Verweise** auf Seiten der Vorlage und auf Wörterbücher zum Herunterladen sind entfernt.
- **Bau:** Android 10 oder neuer, Bau-Werkzeuge und Bibliotheken in eigenen Fassungen.

**30.12.2026, Fassungen 0.2.1 bis 0.2.11**

- **Nach dem Senden:** Startet eine App ihr Textfeld neu, übernimmt die Tastatur den Text, den die App mitschickt, statt mehrmals nachzufragen und jedes Mal zu warten
  (`RichInputConnection.takeOverText`). Eine Anfrage nach der Cursorposition, deren Antwort niemand las, ist entfernt.
- **Einstellungen:** neu geordnet nach dem, was man tun will, Seltenes eingeklappt, Texte in einfacher Sprache (`Pages.kt`). Keine Einstellung ist weggefallen.
- **Leiste über den Tasten:** sechs Knöpfe statt elf, Symbole in einem Strich und in der Farbe der Leiste.
- **Autokorrektur:** ab Werk stärker, und sie arbeitet auch in einzeiligen Feldern, außer bei Suche, Namen und Adressen.
- **Leertaste halten:** bewegt den Cursor in alle Richtungen, statt die Tastaturauswahl zu öffnen. Die steht jetzt im Tastatur-Menü der Leiste, neben den Formen.
- **Zurückwischen:** In den Einstellungen folgt die Seite dem Finger.
- **Wischen:** Wörter lassen sich über die Buchstaben wischen. Die Erkennung stammt aus CleverKeys (GPL-3.0, Commit `8bd2cb2f`), die Dateien liegen
  unter `tribixbite/cleverkeys/swipe` und sind bis auf die im Kopf genannten Stellen unverändert. Angebunden in `Glide.kt`, die Wörter kommen aus unseren Wörterbüchern.
- **Tippfehler lernen:** Was man zweimal gleich verbessert, verbessert die Tastatur dann selbst, zurückgenommene Korrekturen lässt sie sein. Bei mehreren Verbesserungen gilt die häufigste, Neueres zählt mehr (`Typos.kt`, `TyposScreen.kt`, eingehängt in `InputLogic.java` und `Suggest.kt`). „Aus deinem Schreiben lernen“ auszuschalten macht nur Pause, gelöscht wird auf den eigenen Seiten.
- **Anpassen:** Die Stärke der Autokorrektur richtet sich danach, was man zurücknimmt oder von Hand nachholt (`CorrectionStrength.kt`, eingehängt in `InputLogic.java`, `Suggest.kt` und
  `SettingsValues.java`). Oft geschriebene eigene Wörter bleiben unverändert (`DictionaryFacilitatorImpl.isOwnWord`), mit einem vergessenen Wort gehen auch die Verbesserungen dorthin.
- **Treffpunkte der Finger:** Je Buchstabe merkt sich die Tastatur den durchschnittlichen Abstand zur Mitte und verschiebt die Grenze zur Nachbartaste um höchstens zwei Fünftel. Solange zu einer Taste wenig bekannt ist, gilt der Durchschnitt ihrer Reihe
  (`TouchSpots.kt`, eingehängt in `KeyDetector.java`, `KeyboardActionListenerImpl.kt` und `InputLogic.java`). Dazu merkt sie sich, welche Taste jemand oft statt welcher erwischt,
  und erkennt damit stärker vertippte Wörter (`MixUps.kt`, `Certainty.mixUp`, eingehängt in `Suggest.kt` und `InputLogic.java`, 31.12.2026).
- **Reihenfolge beim Lernen:** Jedes Wörterbuch arbeitet seine Aufgaben nacheinander ab (`ExpandableBinaryDictionary.java`). Vorher konnte ein vergessenes Wort wieder hereinkommen.
- **Tastengrößen:** Tasten, Lücken und Ränder haben neue Maße (`config.xml`, `KeyboardParams.addEdgeGap`), und die unterste Buchstabenreihe füllt den Platz neben Umschalt- und Löschtaste (`KeyboardParser.kt`).
- **Zeichen beim Gedrückthalten:** Die Blase sitzt mittig über der Taste und ist so breit wie sie (`PopupKeysKeyboard.java`, `KeyPreviewChoreographer.java`, `KeyPreviewDrawParams.java`). Was eine eigene Taste hat, steht ab Werk nicht noch einmal da, darum haben u und o die Ziffern.
- **Namen der Apps** als Vorschläge: am 29.12.2026 entfernt, seit dem 30.12.2026 wieder da, mit Schalter und ab Werk aus. Sie werden nie von selbst eingesetzt und beim Ausschalten gelöscht (`AppsBinaryDictionary.java`, `AppNames.kt`).
- **Kurze Wörter:** Seltene Kürzel und Exoten („UN“, „mA“) verdrängen kein häufiges Wort mehr, und vertauschte Buchstaben zählen mehr (`Certainty.kt`).
- **Gelernte Wörter ohne Tippfehler:** Was einem bekannten Wort ähnelt, wird erst beim dritten Mal gelernt, und Verbessertes verschwindet wieder. Altes wird einmal aufgeräumt (`LearnedTypos.kt`, eingehängt in `InputLogic.java`, `InputLogicHandler.java`, `LatinIME.java` und `DictionaryFacilitatorImpl.kt`).
- **Verbformen:** „ich turne“ bleibt, auch wenn das Wörterbuch nur „turnen“ kennt (`Certainty.isVerbForm`).
- **Eine Entscheidung statt vieler Regeln (01.01.2027):** Im Deutschen entscheidet eine gemeinsame Wahrscheinlichkeit aus Fingern, Wort und den zwei Wörtern davor, was geschrieben wird (`Decision.kt`, `Meant.kt`, `WordSequences.kt`, eingehängt in `Suggest.kt` und `LatinIME.java`, das Komma in `NgramContext.java` und `NgramContextUtils.java`). Sie erkennt auch ein verfehltes Leerzeichen und lässt zusammengesetzte Hauptwörter stehen. Die folgenden Regeln gelten nur noch, wo es diese Zahlen nicht gibt, also im Englischen.
- **Englisch neben Deutsch:** ab Werk an, abschaltbar (`SecondLanguage.kt`, eingehängt in `Suggest.kt`, `DictionaryFacilitatorImpl.kt`, `SettingsValues.java`, `LatinIME.java`, `SubtypeUtils.kt`, `DictionaryUtils.kt`, `LanguageScreen.kt` und `SubtypeScreen.kt`, 02.01.2027). Ändert man die Sprache vom Gerät, gilt die Änderung (`SubtypeSettings.kt`, `SubtypeUtilsAdditional.kt`).
- **Klare Fälle:** Steht ein Vorschlag weit vor allen anderen, wird er auch bei mehreren falschen Buchstaben eingesetzt (`Certainty.isClear`, eingehängt in `Suggest.kt`).
- **Tippprotokoll:** nur in Testfassungen und ab Werk aus. Es bleibt auf dem Gerät und verfällt nach sieben Tagen (`src/debug/…/TypingLog.kt`, eingehängt in `InputLogic.java`). In der Fassung für alle fehlt es.
- **Lieber keine Verbesserung als eine falsche:** Passt ein zweites Wort fast genauso gut, bleibt das getippte stehen. Getippte Umlaute zählen (`Certainty.kt`).
- **Zwei Wörter auf einmal:** aus dem, was man selbst öfter schreibt, und aus festen Wendungen (`TwoWords.kt`, `Phrases.kt`). Abschaltbar.
- **Zwischenablage-Knopf:** öffnet immer die Seite. Merkt sich die Tastatur nichts, kann man das dort einschalten oder nur einfügen (`ClipboardOffer.kt`, `clipboard_off.xml`, eingehängt in `ClipboardHistoryView.kt`, `KeyboardState.kt` und `InputLogic.java`).
- **Halten einer Taste:** Solange ihre Zeichen zu sehen sind, treten die anderen Tasten zurück (`Veil.kt`, eingehängt in `MainKeyboardView.java`).
- **Emojis:** Die Taste ist ab Werk da. Auf der Seite stehen sie weiter auseinander (`EmojiParser.kt`, `KeyboardView.java`), mit eigenen Symbolen für die Gruppen (`emoji_*.xml`), die der Vorlage für „Material“ und „Rounded“ sind entfernt.
- **Vorschau:** Über „Farben und Stil“ und „Größe und Form“ steht die Tastatur so, wie sie gerade eingestellt ist (`KeyboardPreview.kt`).
- **Weitere Apps:** eine Seite mit Verweisen auf die anderen Apps von Reis wie Nudel im Play Store (`OurApps.kt`). Die Namen und Symbole dieser Apps (`drawable-nodpi/app_*.webp`), der Name „Reis wie Nudel“ und das Symbol dieser App sind Kennzeichen. Nach Abschnitt 7 Buchstabe e der GPL geben wir keine Rechte, sie als Kennzeichen zu nutzen.
- **Bewerten und Problem melden:** zwei Zeilen in den Einstellungen (`MainSettingsScreen.kt`, 31.12.2026). „Problem melden“ öffnet die Mail-App mit einem Text, den man vorher sieht (`ProblemReport.kt`).
- **Akku bei Falthandys:** Der Sensor am Scharnier läuft nur, solange der Bildschirm an ist (`FoldableUtils.kt`, 31.12.2026).
- **Streifen über der obersten Reihe:** Wer dort hintippt, meint die Taste darunter. In der Vorlage wählte das einen Vorschlag (`InputView.java`, `KeyboardSwitcher.java`, `KeyboardBuilder.kt`, `Key.java`, 01.01.2027).
- **Wörterbuch Englisch (USA):** wieder das unveränderte aus Android, ohne die Ergänzungen von OpenBoard.
- **Querformat:** Eine Kamera in der oberen Hälfte des Bildschirms macht die Tastatur nicht mehr schmaler (`ResourceUtils.java`).
- **Pfeiltasten:** Die Taste dafür neben der Leertaste ist ab Werk aus (`Defaults.kt`, 31.12.2026).
- **Passwortmanager:** Ihre Vorschläge sind auch in Feldern ohne Wortvorschläge zu sehen, die Werkzeugleiste klappt dafür weg (`SuggestionStripView.kt`, 31.12.2026).
- **Vibration** ab Werk auch bei „Nicht stören“ (`Defaults.kt`).
- **Erster Buchstabe:** in leeren Feldern immer groß, außer bei Passwörtern, Mail- und Webadressen (`InputTypeUtils.withFirstLetterUpperCase`).
- **Buchstabendreher und Vertipper:** Die Vorschläge bewerten Tippfehler anders (`scoring_params.cpp`), und „ss“ gilt als Schreibweise von „ß“, wenn es das Wort mit „ss“ nicht gibt (`digraph_utils.cpp`). In der Schweiz und in Liechtenstein steht immer „ss“ (`SwissSpelling.kt`). Alltagswörter wie „gehts“ bleiben stehen (`Colloquial.kt`).
- **Geteilte Tastatur:** Die mittleren Buchstaben z, h und b liegen auf beiden Hälften, beide haben eine gerade Kante (`KeyboardBuilder.kt`).
- **Android-Sicherung:** Android darf Einstellungen, Textersetzungen, gelernte Wörter und Tippfehler mitnehmen, zu Google nur verschlüsselt, nie den Verlauf der
  Zwischenablage, abschaltbar (`AndroidBackup.kt`, eingehängt in `BackupRestorePreference.kt` und `App.kt`).

**Von uns, nicht aus der Vorlage:** `app/src/main/java/de/reiswienudel/tastatur/`, `strings_tastatur.xml`, das App-Symbol, die Tests unter `de/reiswienudel`, dazu `PrivacyTest.kt`, `BackupTest.kt`, `ReplacementTest.kt`, `LongPressTest.kt` und `RestartTest.kt`, `tools/apk-pruefen.sh`, `tools/autokorrektur/`
und die Unterlagen in `docs/`. Einzelne eigene Texte entstanden für einen früheren Entwurf
mit einer anderen Vorlage. Aus dieser anderen Vorlage steckt hier nichts.

Was sonst noch von anderen stammt: [docs/lizenzen.md](docs/lizenzen.md).
