# Tastatur

Eine Tastatur für Android mit Vorschlägen, Autokorrektur und Wischen, auf Deutsch und Englisch. Von Reis wie Nudel.

- **Kein Internet.** Die App hat keine Berechtigung dafür. Namen aus den Kontakten und Namen installierter Apps schlägt sie nur vor, wenn man es einschaltet.
- **Gelerntes bleibt auf dem Gerät.** Die Android-Sicherung nimmt es nur verschlüsselt oder beim direkten Umzug mit und lässt sich abschalten. Aus Passwortfeldern und privaten Fenstern wird nichts gelernt.
- **Textersetzung:** „:)“ wird sofort zu 🙂, die Zurücktaste direkt danach macht es rückgängig.

Beruht auf [HeliBoard](https://github.com/HeliBorg/HeliBoard) 4.2 und steht wie die Vorlage unter der [GPL 3](LICENSE). Diese App ist nicht von den Machern von HeliBoard, bitte dort nichts dazu melden.
Herkunft und Änderungen: [NOTICE.md](NOTICE.md). Fremde Bestandteile und ihre Lizenzen: [docs/lizenzen.md](docs/lizenzen.md).

## English

An Android keyboard with suggestions, autocorrection and glide typing for German and English. It has no internet permission, and what it learns stays on the device.
Based on [HeliBoard](https://github.com/HeliBorg/HeliBoard) 4.2, licensed under the [GPL 3](LICENSE). It is not made or supported by the makers of HeliBoard, please don't report anything about it there.
Origin and changes: [NOTICE.md](NOTICE.md) (German). Third-party parts and their licenses: [docs/lizenzen.md](docs/lizenzen.md) (German).

Build it with JDK 21 and NDK 28.0.13004108: `./gradlew :app:assembleDebug`

## Bauen

Braucht das JDK 21 und das NDK 28.0.13004108 für die C++-Bibliothek.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug -Pabi=arm64-v8a
sh tools/apk-pruefen.sh app/build/outputs/apk/debug/app-debug.apk
```

Zwei Tests der Vorlage schlagen auch dort fehl: `insertLetterIntoWordHangulFails` und `detectEmojisAtEndFails`.

Am Gerät, stellt danach die vorher gewählte Tastatur zurück:

```sh
./gradlew :app:connectedDebugAndroidTest -Pabi=arm64-v8a
```

Wie gut die Autokorrektur trifft, misst `tools/autokorrektur/messen.sh` am Mac, ohne Gerät.

## Wo was liegt

| Ordner in `app/src/main/java` | Inhalt |
|---|---|
| `de/reiswienudel/tastatur` | unser Teil: Dienstname, Aussehen (`Look.kt`), Farben der Tasten, Einrichtung, Info, Lizenzen, Lernen und Anpassen |
| `helium314/keyboard` | die Vorlage mit Änderungen, im Kopf der Dateien vermerkt |
| `tribixbite/cleverkeys` | Wischerkennung aus CleverKeys |
| `../jni` | C++-Bibliothek für Wörterbücher und Vorschläge |
