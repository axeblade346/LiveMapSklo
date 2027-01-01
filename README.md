# Livemap HUD for Sklotopolis ( SkillHax V#: 2.3.0 )

A Wurm Unlimited client mod: a live map of the area around you, made for the
[Sklotopolis](https://sklotopolis.com) servers. Fork of Snidor's LiveHudMap 1.8.6-hax-sklo,
which is bdew's 1.8-hax of Ago's LiveHudMap.

Unofficial player mod by Axeblade, not made by the Sklotopolis staff.

## What it does

* **Deeds** from the Sklotopolis web map (deeds.json) for the server you are on, picked by itself on
  login and when you change server (portal, sailing over a border), with the deed name on hover.
  The web map can be up to 24 hours behind: examine a tile in game to be sure.
* **Other players** in local range as dots in their Local tab colours, your own on top.
* **Ores and trees follow your own skills**, with the same limits as the server, agreed with
  Sklotopolis staff: ores within your prospecting range of a mined-out tile, quality as the
  prospecting names (Poor … Utmost) from 20 prospecting and the actual quality from 80;
  tree details within your forestry range.
* **Farm fields** that are ripe, need tending or have only weeds get a coloured border, within your
  farming range.
* **Cave ceiling heights**: hovering a cave ceiling shows its 4 corner heights, how high each corner is
  above the floor and the slope of each border, which the game itself never shows.
* **Cave refresh** (new): newly found veins show without leaving the cave. The round arrow button asks the server for the cave
  around you again, and it also happens by itself when you break a wall and every 2 minutes while you are in a cave. Needs
  [SkloGraphics](https://gitlab.com/Dominikk/SkloGraphics) on your side and on the server (Sklotopolis has it). To turn the automatic one off: Live map options > Caves.
* **How much ore is left** (new): prospecting a vein adds the amount behind the game's line in the Event tab, for example
  "Only a few weeks mining remain here. (between 5000 and 10000)". The ranges are those on Wurmpedia.
* **Options window**: "Live map options" in the game's Options menu has every setting that players change. It is built in, needs no other
  mod, and starts closed. If you also have one of Axeblade's mods with the shared settings list, such as Lighthouse 1.2.1, you
  find it under main menu > Mod settings.
* **Other servers**: web maps by bdew, WurmMapGen and most like them can be set per server, in the window or the console.
  The last good copy is kept for when a web map is offline.
* Picture buttons for Deed, Ply and Fld that grow and shrink with the window (`iconButtons=false` brings back text).
* Server map size set by itself for the ore quality; tile names on hover; cave zoom out to 64 tiles.

Everything is in [Livemap-Changes-by-Axeblade.txt](Livemap-Changes-by-Axeblade.txt) and the settings
in `mods/livemap.properties`.

## Installation

Requires [Ago's client modloader](https://github.com/ago1024/WurmClientModLauncher/releases/latest).

* Close the game.
* Download [LiveMapSklo-2.3.0.zip](https://github.com/axeblade346/livemapsklo/releases/download/2.3.0/LiveMapSklo-2.3.0.zip) from the [releases](../../releases) and extract it into your WurmLauncher
  folder (`...\steamapps\common\Wurm Unlimited\WurmLauncher`), the same as the older versions.
* This should not be extracted directly into the mods folder as it has files that are needed outside of the mod folder.
* The ZIP contains the files and the subfolders as needed to be extracted next to the .exe
* Updating: replacing `mods/livemap.properties` resets your settings. To keep them, leave your own file there; new settings then use
  their defaults.
* In game: `toggle livemap` opens the map. Console (F1): `livemap`, `livemap skillcheck`,
  `livemap deeds`, `livemap players on|off`, `livemap fields on|off`, `livemap warning on|off`, `livemap caveheights on|off`,
  `livemap refresh`, `livemap autorefresh on|off`.

Do not put any other `.properties` file in the `mods` folder: the mod loader treats every one as a mod.

**Downloads:** [LiveMapSklo-2.3.0.zip](https://github.com/axeblade346/livemapsklo/releases/download/2.3.0/LiveMapSklo-2.3.0.zip)
(the map, on when installed) and [LivemapGui-1.2.0.zip](https://github.com/axeblade346/livemapsklo/releases/download/LivemapGui-1.2.0/LivemapGui-1.2.0.zip)
(the separate options window for 2.0.6 and 2.0.7, below; 2.0.8 and newer have it built in).

## Live map options window 1.2.0 (separate mod, no longer needed)

Livemap 2.0.8 and newer have this window built in. The separate mod in [LivemapGui](LivemapGui) is only for Livemap 2.0.6 and 2.0.7
(console: `livemapgui`). Details: [LivemapGui/LivemapGui-README.txt](LivemapGui/LivemapGui-README.txt).

It comes **turned off**: its settings file is `mods/livemapgui.properties_disabled`. To turn it on,
rename it to `livemapgui.properties` (game closed).

## Credits

Based on the work of Ago ([LiveHudMap](https://github.com/ago1024/LiveHudMap)), bdew (1.8-hax) and
Snidor (1.8.6-hax-sklo).

Credits : MightyPiggie for adding the Infinity maps ([fork](https://github.com/MightyPiggie/LiveHudMap)).
Spike for fixing the deed issue that was released on ([Sklotopolis forums](https://sklotopolis.freeforums.net/post/45097/thread)).

Axeblade's note : Due to the way I implemented the deeds and server detection none of their code was
used, but they should still get credit for their work.

No licence file: the original authors keep their rights to their code. These changes are shared with
credits to the original authors and others who's code was not used but still contributed to keeping the mod updated.

________________

## Screenshots

|  |  |
|---|---|
| **Deed Info**<br>![Deed Info](screenshots/Deed_Info.jpg) | **Deeds in Caves**<br>![Deeds in Caves](screenshots/Deeds_in_Caves.png) |
| **Deeds**<br>![Deeds](screenshots/Deeds.png) | **Farms**<br>![Farms](screenshots/Farms.jpg) |
| **Players in local**<br>![Players in local](screenshots/Players_in_local.jpg) | **Prospecting limits**<br>![Prospecting limits](screenshots/Prospecting_limits.png) |
| **Trees info**<br>![Trees info](screenshots/Trees_info.jpg) | **Cave ceiling**<br>![Cave ceiling](screenshots/Cave_Ceiling_info.jpg) |

________________


## Original README (Ago's LiveHudMap)

Sponsored by [Razors Edge (Ages of Urath Saga)](http://forum.wurmonline.com/index.php?/topic/133419-razors-edge-ages-of-urath-saga/) Server

![Flat view](http://i.imgur.com/uTrcTix.png) ![3D view](http://i.imgur.com/BIOwfvm.png) ![Topgraphic view](http://i.imgur.com/oEuKg7j.png) ![Cave view](http://i.imgur.com/OChWVAh.png)
