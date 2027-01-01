Livemap HUD for Sklotopolis ( SkillHax V#: 2.3.0 ) - by Axeblade
A fork of Snidor's LiveHudMap 1.8.6-hax-sklo (bdew's 1.8-hax of Ago's LiveHudMap).
Based on the work of Ago, bdew and Snidor.
Credits : MightyPiggie for adding the Infinity maps. Spike for fixing the deed issue.
Axeblade's note : Due to the way I implemented the deeds and server detection none of their code was used,
but they should still get credit for their work.
Unofficial player mod, not by the Sklotopolis staff.

Install: close the game, then extract this zip into your WurmLauncher folder
(...\steamapps\common\Wurm Unlimited\WurmLauncher), the same as the older versions, and allow it to replace files.
  mods\livemap\livemap.jar        the mod
  mods\livemap.properties         settings (replacing it resets your settings: keep a copy if you changed it)
  mods\livemap.config             how the web map's deeds.json is read (do NOT edit unless you are VERY sure)
  lib\json-simple-1.1.1.jar       needed to read deeds.json (the same one the older versions used)
Do not put any other .properties file in the mods folder: the mod loader treats every one as a mod.

In game: "toggle livemap" opens the map. Drag the grip at its bottom right to make it bigger or smaller. Console (F1): livemap, livemap deeds, livemap skillcheck,
livemap players on|off, livemap fields on|off, livemap warning on|off, livemap caveheights on|off,
livemap refresh, livemap autorefresh on|off, serversize <n>. All settings: Live map options in the Options menu (built in).
What changed: Livemap-Changes-by-Axeblade.txt. Source: https://github.com/axeblade346/livemapsklo
