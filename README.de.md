> **Forge 1.20.1 Branch.** Dieser Branch enthält den Port von Atmos: Weather auf Minecraft Forge 1.20.1 (Forge 47.4 oder neuer). Bauen mit `./gradlew build`, die Mod Jar liegt danach in `build/libs`. Die Fabric Version liegt auf `main`.

<p align="center">
  <img src="src/main/resources/assets/atmos/icon.png" alt="" width="128">
</p>

<h1 align="center">Atmos: Weather</h1>

<p align="center">Eine Fabric-Mod, die das An/Aus-Wetter von Minecraft durch Wetter ersetzt, das sich wirklich bewegt: Fronten, örtlicher Regen, Gewitter, Tornados, Hagel, Blizzards, Hurrikans, Jahreszeiten und Nether-Stürme.</p>

<p align="center">
  <a href="https://modrinth.com/mod/atmos-weather"><img alt="Modrinth" src="https://img.shields.io/badge/Download_auf-Modrinth-1bd96a?style=for-the-badge&logo=modrinth&logoColor=white"></a>
  <a href="https://www.curseforge.com/minecraft/mc-mods/atmos-weather"><img alt="CurseForge" src="https://img.shields.io/badge/Download_auf-CurseForge-f16436?style=for-the-badge&logo=curseforge&logoColor=white"></a>
  <a href="https://github.com/KecksKruemmel/atmos/releases/latest"><img alt="GitHub" src="https://img.shields.io/badge/Download_auf-GitHub-24292e?style=for-the-badge&logo=github&logoColor=white"></a>
</p>

<p align="center">
  <img alt="Minecraft" src="https://img.shields.io/badge/Minecraft-1.21.11-5b8731">
  <img alt="Fabric" src="https://img.shields.io/badge/Loader-Fabric-dbd0b4">
  <a href="LICENSE"><img alt="License" src="https://img.shields.io/badge/License-LGPL--3.0-blue"></a>
  <a href="https://github.com/KecksKruemmel/atmos/releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/KecksKruemmel/atmos/total?label=GitHub%20downloads"></a>
</p>

<p align="center"><a href="README.md">English version</a></p>

<p align="center">
  <img src="docs/images/tornado.png" alt="Tornado über einer Ebene">
</p>

## Was die Mod macht

**Das Wetter ist örtlich.** Es regnet unter den Wolken und sonst nirgends. Du kannst in der Sonne stehen und zusehen, wie ein paar hundert Blöcke weiter ein Schauer durchzieht. Jeder Spieler hat sein eigenes Wetter um sich herum, auf einem Server sehen Leute an verschiedenen Orten also auch einen anderen Himmel.

**Druckgebiete und Fronten.** Tiefs bringen Warm-, Kalt- und Okklusionsfronten mit langen Wolken- und Regenbändern. Hochs räumen den Himmel frei, im Winter bleibt darunter aber oft grauer Hochnebel hängen. Vor einer Front zieht sich der ganze Himmel zu, statt dass nur ein paar Wolken herumhängen.

**Gewitter, Superzellen und Tornados.** Gewitter wachsen, regnen sich aus und fallen in sich zusammen. Superzellen können Hagel bringen und Tornados von EF0 bis EF5 bilden. Ein Tornado reißt Blöcke heraus, wirft Trümmer herum und zieht alles an, was zu nah steht. Mit eingeschalteter Reparatur wird der Schaden eine Weile nach dem Sturm wieder aufgebaut, auch Fackeln und Schilder, die an zerstörten Blöcken hingen.

**Hagel.** Von erbsengroß bis tennisballgroß. Auf der realistischen Stufe gehen Glas und Felder kaputt, Bäume verlieren Laub, und wer ohne Dach draußen steht, nimmt Schaden. Ein Helm hilft. Der Hagel bleibt eine Zeit lang liegen und schmilzt dann.

**Blizzards und Hurrikans.** Ein Blizzard bringt Whiteout, Schneeverwehungen und Kälte, die dich einfriert, wenn du nicht passend angezogen bist. Hurrikans entstehen über warmem Meer, ziehen mit Regenbändern und ruhigem Auge auf die Küste zu und drücken eine Sturmflut an Land, die danach wieder abläuft. Der Wind schiebt Spieler, Mobs, Items und Boote weg, solange kein Dach und keine Wand schützt, und in den Regenbändern können kurze Tornados entstehen. Im Chat steht, wann die Eyewall kommt und wie lange das Auge noch dauert.

**Nebel.** Morgennebel in Tälern und über Seen, Seenebel und trübe Luft an Warmfronten.

![Starkregen](docs/images/rain-heavy.png)

## Jahreszeiten

Das Jahr läuft Frühling, Sommer, Herbst, Winter. Laub und Gras färben sich um, im Winter schneit es auch in normalen Biomen und Seen frieren zu, im Frühling taut alles wieder. Hurrikans kommen vor allem im Spätsommer, Blizzards im Winter. Eine Jahreszeit dauert standardmäßig 8 Spieltage, einstellbar sind 4, 8, 16 oder 32. Neue Chunks werden nicht gefroren generiert, nur weil gerade Winter ist.

<img src="docs/images/autumn.png" alt="Herbst" width="49%"> <img src="docs/images/winter.png" alt="Winter" width="49%">

## Der Nether

Der Nether hat jetzt eigenes Wetter. Über den Basaltdeltas wehen Aschestürme, in den Ödlanden regnet es Glut, durch Karmesin- und Wirrwälder treiben Sporenwolken, und über die Seelensandtäler fegen Seelenstürme. Auf der harten Stufe hat das Folgen: Asche bremst dich, Glut setzt dich in Brand und lässt Feuer in der Nähe eine Zeit lang übergreifen, Sporen machen schwindlig oder blind und lassen Pilze und Pflanzen wachsen. Unter einem Dach passiert nichts.

## Radar, Sirenen und Schutzräume

**Wetterradar.** Rechtsklick auf den Radarblock zeigt eine Reflektivitätskarte wie auf echten Wetterseiten: das Gelände um dich, Regen in dBZ-Farben, Fronten, Hoch- und Tiefdruckzentren, Hakenechos an Superzellen, Hurrikans und Tornadospuren. Dazu eine Vorhersage für die nächsten 20 Minuten, Jahreszeit und Temperatur.

![Radar](docs/images/radar.png)

**Sirenen.** Drei Stück, aus echten Aufnahmen: die deutsche Motorsirene E57 (mit Entwarnung), eine amerikanische Tornadosirene und eine pneumatische Hochleistungssirene. Sie heulen los, wenn ein Tornado näherkommt, und geben ein Redstone-Signal. Rechtsklick startet einen Probealarm.

**Schutzräume.** Sturmkeller, Hausschutzräume mit Schleuse, Garagenbunker und ein größerer Bunker in Dörfern. Sie sind aus eigenen Blöcken gebaut: Schalungsbeton, Stahlregale, Wasserkanister, Bunkerlampen, ein Lüftungsgerät mit Handkurbel, Druckschutztüren, Notausgangsschilder und Erste-Hilfe-Schränke. Wenn die Sirene geht, rennen die Dorfbewohner in den Bunker und Eisengolems bewachen den Eingang.

Außerdem gibt es ein Wetterradio, Dosenessen, Notrationen, Verbandskästen und Schutzraumschilder.

![Dorfbunker](docs/images/village-shelter.png)

## Einstellungen

**K** drücken in einer Welt (oder über Mod Menu). Ändern dürfen nur Operatoren und der Besitzer der Welt. Alles lässt sich einzeln abschalten oder abschwächen: Tornados, Zerstörung, Reparatur, Hagel, Nebel, Blizzards, Hurrikans, Sturmflut, Flucht der Dorfbewohner, Jahreszeiten, Länge der Jahreszeiten und Nether-Wetter.

![Einstellungen](docs/images/settings.png)

Dieselben Einstellungen stehen auch in einer Datei. Jede Welt hat ihre eigene `serverconfig/atmos.toml` im Weltordner. Nach dem Bearbeiten den Server neu starten oder `/atmos reload` eingeben. In `config/atmos.toml` stehen die Startwerte für neue Welten, praktisch für Modpacks.

Du willst nur das Nether Wetter? Setz `overworld_weather = false`, dann hat die Oberwelt wieder das normale Minecraft Wetter.

## Befehle

`/atmos status` darf jeder. Alles andere braucht Operator-Rechte.

| Befehl | Wirkung |
|---|---|
| `/atmos status` | Wetter an deiner Position |
| `/atmos storm` | Ein Gewitter zieht auf dich zu |
| `/atmos supercell` | Eine Superzelle zieht auf dich zu |
| `/atmos tornado [ef]` | Eine Superzelle mit Tornado (EF0 bis EF5) |
| `/atmos front` | Im Westen bildet sich ein Tief mit Fronten |
| `/atmos high` | Über dir bildet sich ein Hoch |
| `/atmos blizzard` | Ein Blizzard um dich herum |
| `/atmos hurricane [kategorie]` | Ein Hurrikan entsteht auf See und kommt auf dich zu (0 = Tropensturm, bis 5) |
| `/atmos season [spring\|summer\|autumn\|winter]` | Zeigt oder setzt die Jahreszeit |
| `/atmos nether <art>` | Ein Nether-Sturm, wo du stehst: `ash`, `embers`, `crimson_spores`, `warped_spores`, `soul` |
| `/atmos clear` | Entfernt alles Wetter für einen Tag |
| `/atmos destruction <true\|false>` | Tornadoschäden an oder aus |
| `/atmos repair <true\|false>` | Reparatur nach Stürmen an oder aus |
| `/atmos set <einstellung> <stufe>` | Setzt einen Menüwert direkt, z. B. `/atmos set hail 1` |
| `/atmos reload` | Liest `serverconfig/atmos.toml` neu ein |

Namen für `set`: `tornados`, `destruction`, `repair`, `hail`, `fog`, `blizzard`, `hurricanes`, `storm_surge`, `villager_flight`, `seasons`, `season_length`, `nether_weather`, `overworld_weather`, `hurricane_wind`.

## Installation

Du brauchst Minecraft 1.21.11, den [Fabric Loader](https://fabricmc.net/use/) und die [Fabric API](https://modrinth.com/mod/fabric-api). Die Jar kommt zusammen mit der Fabric API in den `mods`-Ordner. [Mod Menu](https://modrinth.com/mod/modmenu) ist optional. Die Mod muss auf dem Server und auf dem Client installiert sein. Shaderpacks laufen über [Iris](https://modrinth.com/mod/iris). Complementary zeichnet zusätzlich eigene Blockwolken; die lassen sich unter Atmosphere, Clouds, Cloud Style abschalten, wenn du nur die Atmos-Wolken willst. Gibt es eine neue Version, sagt dir eine Chatmeldung Bescheid.

## Selbst bauen

Dafür brauchst du JDK 25.

```
./gradlew build
```

Die Jar liegt danach in `build/libs/`. `./gradlew runClientGameTest` startet einen Client, der die Testwelten durchläuft und Screenshots macht.

## Sounds

Die Sounds sind echte Aufnahmen, für das Spiel zu Schleifen geschnitten. Wer was aufgenommen hat und unter welcher Lizenz, steht in [SOUNDS.md](SOUNDS.md). Ein paar Dateien stehen unter CC BY-SA 4.0 und behalten diese Lizenz, der Rest ist CC0 oder gemeinfrei.

## Lizenz

Der Code steht unter der [GNU LGPL 3.0](LICENSE). Die Sounddateien behalten die Lizenzen ihrer Quellen, siehe [SOUNDS.md](SOUNDS.md).
