> **Forge 1.20.1 branch.** This branch contains the port of Atmos: Weather to Minecraft Forge 1.20.1 (Forge 47.4+). Build with `./gradlew build`, the mod jar ends up in `build/libs`. The Fabric version lives on `main`.

<p align="center">
  <img src="src/main/resources/assets/atmos/icon.png" alt="" width="128">
</p>

<h1 align="center">Atmos: Weather</h1>

<p align="center">A Fabric mod that replaces Minecraft's on/off weather with weather that actually moves: fronts, local rain, thunderstorms, tornadoes, hail, blizzards, hurricanes, seasons and Nether storms.</p>

<p align="center">
  <a href="https://modrinth.com/mod/atmos-weather"><img alt="Modrinth" src="https://img.shields.io/badge/Download_on-Modrinth-1bd96a?style=for-the-badge&logo=modrinth&logoColor=white"></a>
  <a href="https://www.curseforge.com/minecraft/mc-mods/atmos-weather"><img alt="CurseForge" src="https://img.shields.io/badge/Download_on-CurseForge-f16436?style=for-the-badge&logo=curseforge&logoColor=white"></a>
  <a href="https://github.com/KecksKruemmel/atmos/releases/latest"><img alt="GitHub" src="https://img.shields.io/badge/Download_on-GitHub-24292e?style=for-the-badge&logo=github&logoColor=white"></a>
</p>

<p align="center">
  <img alt="Minecraft" src="https://img.shields.io/badge/Minecraft-1.21.11-5b8731">
  <img alt="Fabric" src="https://img.shields.io/badge/Loader-Fabric-dbd0b4">
  <a href="LICENSE"><img alt="License" src="https://img.shields.io/badge/License-LGPL--3.0-blue"></a>
  <a href="https://github.com/KecksKruemmel/atmos/releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/KecksKruemmel/atmos/total?label=GitHub%20downloads"></a>
</p>

<p align="center"><a href="README.de.md">Deutsche Version</a></p>

<p align="center">
  <img src="docs/images/tornado.png" alt="Tornado crossing a plain">
</p>

## What it does

**The weather is local.** It rains under the clouds and nowhere else. You can stand in sunshine and watch a shower pass a few hundred blocks away. Every player gets their own weather around them, so on a server people in different places see different skies.

**Pressure systems and fronts.** Lows bring warm, cold and occluded fronts with long bands of cloud and rain. Highs clear the sky. In winter they leave grey low cloud behind, and fronts pull a proper overcast over the whole sky instead of a few loose clouds.

**Thunderstorms, supercells and tornadoes.** Storms grow, rain out and die. Supercells can drop hail and spin up tornadoes from EF0 to EF5. A tornado tears up blocks, throws debris around and pulls in whatever stands too close. If you turn on repair, the damage is put back a while after the storm, including torches and signs that were attached to broken blocks.

**Hail.** Pea-sized up to tennis-ball-sized. On the realistic setting it breaks glass and crops, strips leaves and hurts you if you are outside without a roof. A helmet helps. The hail stays on the ground for a while and then melts.

**Blizzards and hurricanes.** Blizzards bring whiteout, drifts and cold that freezes you if you are not dressed for it. Hurricanes form over warm ocean, head for the coast with spiral rain bands and a calm eye, and push a storm surge onto the land that drains away again later. The wind shoves players, mobs, items and boats around unless a roof or a wall protects them, and short tornadoes can form in the rain bands. The chat tells you when the eyewall arrives and how long the eye will last.

**Fog.** Morning fog in valleys and over lakes, sea fog, and murk along warm fronts.

![Heavy rain](docs/images/rain-heavy.png)

## Seasons

The year runs spring, summer, autumn and winter. Leaves and grass change colour, in winter it snows in normal biomes and lakes freeze over, and in spring it all thaws again. Hurricanes mostly turn up in late summer, blizzards in winter. A season lasts 8 in-game days by default; you can set 4, 8, 16 or 32. New chunks are not generated frozen just because it happens to be winter.

<img src="docs/images/autumn.png" alt="Autumn" width="49%"> <img src="docs/images/winter.png" alt="Winter" width="49%">

## The Nether

The Nether has its own weather instead of none. Ash storms blow over the basalt deltas, embers rain down in the wastes, spore clouds drift through the crimson and warped forests, and soul storms howl across the soul sand valleys. On the harsh setting they do things to you (ash slows you down, embers set you on fire and make nearby fires spread for a while, spores make you dizzy or blind and let fungi and plants grow). Stand under a roof and you are fine.

## Radar, sirens and shelters

**Weather radar.** Right-click the radar block for a reflectivity map like the ones on real weather sites: the land around you, rain in dBZ colours, fronts, pressure centres, hook echoes on supercells, hurricanes and tornado tracks. There is a forecast for the next 20 minutes and the current season and temperature.

![Radar](docs/images/radar.png)

**Sirens.** Three of them, made from real recordings: a German E57 motor siren (with an all-clear tone), an American tornado siren and a pneumatic high-power siren. They go off when a tornado gets close and give a redstone signal. Right-click for a test alarm.

**Shelters.** Storm cellars, house shelters with an airlock, garage bunkers and a bigger bunker in villages. They are built from their own blocks: board-formed concrete, steel shelves, water canisters, bunker lamps, a ventilation unit with a hand crank, blast doors, exit signs and first aid cabinets. When a siren goes off, villagers run for the bunker and iron golems guard the entrance.

There is also a weather radio, canned food, emergency rations, first aid kits and shelter signs.

![Village shelter](docs/images/village-shelter.png)

## Settings

Press **K** in a world (or use Mod Menu). Only operators and the world owner can change things. Everything can be turned off or toned down on its own: tornadoes, destruction, repair, hail, fog, blizzards, hurricanes, storm surge, villagers taking shelter, seasons, season length and Nether weather.

![Settings](docs/images/settings.png)

The same settings are in a file. Each world has its own `serverconfig/atmos.toml` in the world folder; after editing it, restart the server or run `/atmos reload`. `config/atmos.toml` holds the values new worlds start with, which is handy for modpacks.

Only want the Nether weather? Set `overworld_weather = false` and the overworld goes back to normal Minecraft weather.

## Commands

`/atmos status` works for everyone. The rest needs operator rights.

| Command | What it does |
|---|---|
| `/atmos status` | Weather at your position |
| `/atmos storm` | A thunderstorm heads your way |
| `/atmos supercell` | A supercell heads your way |
| `/atmos tornado [ef]` | A supercell with a tornado (EF0 to EF5) |
| `/atmos front` | A low with fronts forms to the west |
| `/atmos high` | A high forms above you |
| `/atmos blizzard` | A blizzard around you |
| `/atmos hurricane [category]` | A hurricane forms at sea and comes for you (0 = tropical storm, up to 5) |
| `/atmos season [spring\|summer\|autumn\|winter]` | Shows or sets the season |
| `/atmos nether <type>` | Starts a Nether storm where you stand: `ash`, `embers`, `crimson_spores`, `warped_spores`, `soul` |
| `/atmos clear` | Removes all weather for a day |
| `/atmos destruction <true\|false>` | Tornado damage on or off |
| `/atmos repair <true\|false>` | Repair after storms on or off |
| `/atmos set <setting> <level>` | Sets a menu value directly, e.g. `/atmos set hail 1` |
| `/atmos reload` | Reads `serverconfig/atmos.toml` again |

Keys for `set`: `tornados`, `destruction`, `repair`, `hail`, `fog`, `blizzard`, `hurricanes`, `storm_surge`, `villager_flight`, `seasons`, `season_length`, `nether_weather`, `overworld_weather`, `hurricane_wind`.

## Installing

You need Minecraft 1.21.11, the [Fabric Loader](https://fabricmc.net/use/) and [Fabric API](https://modrinth.com/mod/fabric-api). Drop the jar into your `mods` folder next to Fabric API. [Mod Menu](https://modrinth.com/mod/modmenu) is optional. The mod has to be on the server and on the client. Shader packs work through [Iris](https://modrinth.com/mod/iris). Complementary draws its own blocky clouds on top of ours; turn them off under Atmosphere, Clouds, Cloud Style if you only want the Atmos clouds. A chat message tells you when a new version is out.

## Building

You need JDK 25.

```
./gradlew build
```

The jar ends up in `build/libs/`. `./gradlew runClientGameTest` starts a client that runs through the test worlds and takes screenshots.

## Sounds

The sounds are real recordings, cut into loops for the game. Who recorded what and under which license is in [SOUNDS.md](SOUNDS.md). A few files are CC BY-SA 4.0 and stay under that license; the rest are CC0 or public domain.

## License

The code is under the [GNU LGPL 3.0](LICENSE). Sound files keep the licenses of their sources, see [SOUNDS.md](SOUNDS.md).
