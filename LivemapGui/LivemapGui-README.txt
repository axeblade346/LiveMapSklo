Live map options window 1.2.0 (optional add-on for the Livemap HUD for Sklotopolis 2.0.6+) - by Axeblade

Adds "Live map options" to the game's Options menu (console: livemapgui opens/closes it), with every
setting of mods/livemap.properties that players change:
  Map: high-res map (used from the next login)
  Deeds: show, minutes between checks of the web map, daily-update warning, Refresh web map now, which server and
         how many deeds; for the server you are on: its web map or deed file, its map picture (one full map or the
         first tile, 0.0.png) and which of the two it is
  Farm fields: show, ripe / needs tending / only weeds colours
  Caves: ceiling heights on hover
  Players: show, server name colours, dot colours (you, everyone else, citizens/alliance, friends,
           GM / Arch GM, Dev), dot borders and border colours
On/Off and the drop-downs change the map straight away; text boxes on Enter or with Apply. Each colour's
name is drawn in that colour (dark colours with a thin light outline, so they stay readable). Colours: #HEX_Colour, HEX_Colour or R,G,B, e.g. #FF8800, FF8800 or 255,136,0.
Long lines wrap when the window is narrow. The line at the bottom is green when a change was accepted
("playerColour : 55,135,153 (not saved yet)") and red when something is wrong
("playerColour : not a colour (use #HEX_Colour, HEX_Colour or R,G,B)").
Save writes the values into mods/livemap.properties (only those lines change,
your comments stay). Reset goes back to what is in the file.
Settings not in the window (hostileColour, size.<server>=..., livemap.config) still work from the files.
Save writes the British ...Colour names (myColour, playerColour ...); an older file's ...Color line is
replaced by the new name, which Livemap 2.0.4 and newer read. This window needs Livemap 2.0.6 or newer.

Install: copy livemapgui.properties_disabled (renamed to livemapgui.properties) and the livemapgui folder into WurmLauncher\mods.
Livemap 2.0.8 from this repository already has this window built in, so it does not need this mod; use it with 2.0.6
or 2.0.7. Having both is harmless: the window is only added once.
Needs the Livemap mod. Without it this window is simply not added (a line in client.log says so);
nothing else happens. Uninstall: delete livemapgui.properties and the livemapgui folder.
