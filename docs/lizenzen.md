# Was in der App steckt

Die App als Ganzes steht unter **GPL-3.0**. Alles, was mit hineinkommt, muss dazu passen. Geprüft am 29.12.2026 am Commit `0c60dffb` der Vorlage.

## 1. GPL-3.0

| Bestandteil | Wo | Herkunft |
|---|---|---|
| HeliBoard 4.2, eigener Teil | Dateien mit `GPL-3.0-only` oder `Apache-2.0 AND GPL-3.0-only` | https://github.com/HeliBorg/HeliBoard, davor OpenBoard |
| CleverKeys, nur die Wischerkennung | `tribixbite/cleverkeys/swipe` (10 Dateien) und `assets/models/ctc_swipe_encoder.onnx` | https://github.com/tribixbite/CleverKeys, Commit `8bd2cb2f`. Nach dem Vermerk dort eine Umsetzung der `swipe-library` von FUTO (GPL-3.0). Das Netz haben die Macher nach eigenen Angaben mit den Wischdaten von FUTO und How-We-Swipe (beide MIT) selbst trainiert, nachprüfen lässt sich das am Quelltext nicht. **Nicht übernommen:** ihre Wörterbücher und Sprachmodelle |
| Unser Teil | `de/reiswienudel/tastatur`, `strings_tastatur.xml`, App-Symbol, Tests | neu geschrieben |

## 2. Apache-2.0

| Bestandteil | Wo | Herkunft |
|---|---|---|
| Tastatur von Android (LatinIME) | Dateien mit `Apache-2.0`, die ganze C++-Bibliothek in `jni` | Android Open Source Project, einzelne Teile LineageOS |
| Teile von FlorisBoard | `keyboard_parser/floris` | https://github.com/florisboard/florisboard |
| Wörterbücher Englisch (USA) und Englisch (Großbritannien) | `assets/dicts/main_en-*.dict` | Aus Android, Fassung 54 vom 31.10.2014 (steht im Kopf der Dateien). Englisch (USA) ist `main_en.dict` aus der Tastatur von Android, so wie sie im ersten Commit von OpenBoard steht (`797ee4f5`, SHA-256 `581e0a428fff00d4ac574866596d6de9408bb76d1ce9626e34c887113713253f`), also ohne die späteren Ergänzungen von OpenBoard. Englisch (Großbritannien) hat dieselben Wörter wie Android. Android hat nur einen Lizenzvermerk für das ganze Projekt, Apache-2.0 |
| Symbole auf Tasten und in der Leiste | `res/drawable/ic_*`, `sym_*` | Vorlage. Material Symbols von Google, einige von pictogrammers.com (Material Design Icons), Inkognito nach creazilla.com, alle dort als Apache-2.0 bezeichnet. Vermerk steht nicht in jeder Datei |
| Bibliotheken | siehe Abschnitt 5 | |

## 3. CC BY-SA 4.0

Nur das Logo von HeliBoard. **Nicht enthalten**, es ist durch ein eigenes Symbol ersetzt.

## 4. Weitere

| Bestandteil | Lizenz | Wo |
|---|---|---|
| Wörterbuch Deutsch | CC BY 4.0, Universität Leipzig (Wortschatz) | `assets/dicts/main_de.dict`, unverändert von codeberg.org/Helium314/aosp-dictionaries, Commit `ff0cd52be8d9`, Fassung 18 vom 26.09.2023, 10.741.643 Bytes, SHA-256 `14e94e229ba51fce0f40cab8a7dcfec4085c183712898f8a14d2016478ff6d1b`. Die Nennung steht in der App unter „Lizenzen“ |
| Häufigkeit von Wörtern und Wortfolgen, Deutsch | CC BY 2.0 FR, Tatoeba und seine Beitragenden | `assets/word_sequences/de.bin`, von `tools/autokorrektur/folgen.py` gezählt in `deu_sentences.tsv.bz2` von downloads.tatoeba.org, Stand 26.12.2026, SHA-256 `dc56c411041fed2d56e3e98e203818da32906f76e1bb102c7236acc1bcd2c294`. Es sind nur Anzahlen darin, keine Sätze. |
| Emojis, Auswahl und Reihenfolge | Unicode-3.0 | `assets/emoji/*.txt`, von HeliBoard aus den Unicode-Daten 17.0 erzeugt |
| Namen und Wörter zu den Emojis, Deutsch und Englisch | Unicode-3.0 | `assets/emoji_words/*.txt`, von `tools/emoji_woerter.py` aus CLDR 49.1 erzeugt (github.com/unicode-org/cldr, `release-49-1`, `common/annotations` und `annotationsDerived`). Nichts von Signal |
| Muster zum Erkennen von Emojis | MIT | `latin/common/Emoji.kt`, nach mathiasbynens/emoji-test-regex-pattern |
| Khipro, Eingaberegeln für Bengalisch (nicht angeboten) | MIT, rank_coder | `assets/bn-khipro.mim`, genutzt von `event/BnKhiproCombiner.kt` |
| Lucide 1.96.0 | ISC, einzelne Symbole aus Feather unter MIT | `res/drawable/lucide_*.xml`, von `tools/lucide.py` direkt bei Lucide geholt |
| ONNX Runtime 1.21.1 | MIT, Microsoft | Bibliothek `com.microsoft.onnxruntime:onnxruntime-android`, rechnet das Netz auf dem Gerät |

Schriften bringt die App keine mit. **Nicht enthalten** sind die geschlossene Wischbibliothek von Google und die fertigen Wörterbücher für Emojis aus dem Archiv von HeliBoard (dort steckt AGPL von Signal drin).

Die Wortlisten in `assets/glide` sind Auszüge aus diesen Wörterbüchern (die 80.000 häufigsten Wörter, von `tools/glide_woerter.py`) und stehen unter derselben Lizenz wie das jeweilige Wörterbuch.

## 5. Bibliotheken

Aus dem Bau gelesen (`./gradlew -q :app:listLibraries`) und mit den Lizenzangaben der Pakete verglichen: 84 Einträge, alle Apache-2.0.

- AndroidX und Jetpack Compose (Google), Kotlin und kotlinx (JetBrains)
- `colorpicker-compose` 1.1.3 (skydoves), `reorderable` 3.1.0 (Calvin Liang)
- `jspecify` 1.0.0, `listenablefuture` 1.0 (Guava, Google; die Lizenz steht im übergeordneten Paket)

Dazu kommt `libc++` aus dem NDK, fest in unsere C++-Bibliothek eingebaut (Apache-2.0 mit LLVM-Ausnahme).

## 5a. Kleine Stücke fremden Codes in der Vorlage

| Woher | Wo unter `helium314/keyboard` | Lizenz |
|---|---|---|
| StreetComplete | `settings/SearchScreen.kt`, `settings/dialogs/ConfirmationDialog.kt`, `settings/dialogs/ListPickerDialog.kt`, `settings/preferences/Preference.kt` | GPL-3.0 |
| Simple Keyboard | `latin/LatinIME.java`, `latin/utils/InputMethodPicker.kt` | Apache-2.0 |
| Pebble | `latin/common/StringUtils.kt` | Apache-2.0 |
| Kotlin | `latin/utils/Ktx.kt` | Apache-2.0 |
| LineageOS | `latin/spellcheck/AndroidWordLevelSpellCheckerSession.kt` | Apache-2.0 |
| AndroidX | `latin/utils/FoldableUtils.kt`, `settings/dialogs/ThreeButtonAlertDialog.kt` | Apache-2.0 |

**Quellcode:** https://github.com/baerenmarke90/tastatur, die Adresse steht auch in der App unter „Über die App“.

## 6. Aussehen, von uns

`Look.kt` enthält nur Zahlen: Farben hell und dunkel, Ecken, Abstände, Schriftgrößen, Zeiten. Die Datei ist für diese App geschrieben und steht mit ihr unter **GPL-3.0**. `Parts.kt`, `PageMotion.kt`,
Einrichtung und Info sind eigene Seiten aus gewöhnlichem Material 3. Fremde oder geschlossene Bausteine für das Aussehen sind nicht eingebunden.
