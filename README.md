# Abysse: test builds

Download `abysse-1.8.0.jar` (button "Download raw file"), put it with GeckoLib (NeoForge, Minecraft 26.3) in the mods folder of NeoForge 26.3.0.119.
Create a NEW world (old worlds do not get the new terrain, routes and city). If you kept an old
`config/abysse-startup.toml`, delete it: the old keys `holeRadius` and `distance` are now ignored.

Version 1.8.0: layer 3 rebuilt: the Great Fault is a network of narrow natural caves in the wall (no marked path, four ways of about an hour, refuges with a bed, Neritantan cavities, halls, crevasses, windows on the void), hard rock, crawls, Neritantans that lead the way and can be tamed, deadly Madokajacks outside the wall, a pirate wreck jutting out of the wall at 3,000 m with the Crimson Splitjaw and its treasure, 70 hidden niches with six third-grade relics, sounds of the caves. New world required.
Version 1.7.3: smoother passage from layer 1 to layer 2 (no slits under the last ledges, jungle trees from 950 m getting denser, blended colours and mist), giant chains in the inverted forest instead of vanilla chains.
Version 1.7.2: layer 2 finished: no more tunnel cutting under another path in the neck, lying trunks along the paths of the plateaus, more giant leaves.

Version 1.7.1: the path along the rim of the neck no longer hangs over the hole in places.

Version 1.7.0: layer 2 rebuilt (plateaus ever more wooded closing into a neck, giant leaves, the inverted forest of hanging trees in violet mist with walkways, the Seekers' Camp as a moss ball with ten seekers, four ways of about half an hour that all pass by the camp, inbyo dens, the great nest of the Weeper Mother, six forest relics in hollow trunks and clumps, sounds of each zone, no pressure in layer 2). New world required.

Version 1.6.0: layer 1 rebuilt (tiers, waterfalls, giant trunks, 4 ways of half an hour, relic caches, Hammerbeak nests, small trees, huts, stone arches, lakes with a spring and a landing stage, camps with a bed, watchtowers, digs, about 390 pots of low relics) and a softer curse. New world required.

Version 1.3.1: fixes seen in game: the port and the mouth of its cove slope gently to the water, grassy hills,
rusty tin roofs in the Lowtown, better views for /abysse orth mill|rim|wall|sea.

Version 1.3.0: Orth rebuilt: a dense town of about 7,800 houses in four quarters (the South walled), the great
square, platform, guild, market, inn, forge, orphanage, museum, a steep ring mountain with windmills and a tunnel,
green hills to an irregular coast, the port in its cove. New worlds only.

Version 1.2.6: option « Pause de Distant Horizons dans l'Abysse » (Mods → Abysse → Config): turn it off on a
powerful computer to keep Distant Horizons everywhere.

Version 1.2.5: inside the Abyss the server loads chunks only as far as the haze lets you see.

Version 1.2.4: lighter generation: 64 blocks of rock behind the walls of the Abyss (was 400), no random caves,
bedrock grows in ragged like the roof of the nether before the closed shell. New worlds only.

Version 1.2.3: with Distant Horizons, its far terrain is paused inside the Abyss (hidden by the haze anyway),
which saves most of the processor and memory there.

Version 1.2.2: the Ido Front is a walled city (square houses of one or two levels, narrow alleys, four great halls)
with a purple beacon over the elevator; fixed: at the bottom the elevator went back up with its riders.

Version 1.2.1: lighter haze in layer 6 (the city is seen about twice as far, the Fanal is no longer foggy).

Version 1.2.0: layer 6 rebuilt. Under the Sea of Corpses (now 2 km wide down to its floor) the layer is a
funnel narrowing from 2 km to 600 m, covered by one immense ruined city: a spiral street of 14 turns with
buildings, cliff dwellings, giant tilted towers, arches and domes, in a golden haze (`/abysse city <turn>`).
Le Fanal, the living city of the Narehates, is inside a giant mushroom with hot springs, near the elevator
(`/abysse village`). The turbinid dragons are peaceful giants about 35 m tall that roam the city alone and only
fight back when hurt.

Version 1.1.2: every creature has its own sounds (calls, hurt, death, attack, special), made with ElevenLabs.

Version 1.1.1: new textures for the items, relics, whistles, blocks and spawn eggs (drawn with PixelLab);
the creatures are unchanged.

Version 1.1.0 (series 2): the world gets its icon without the screenshot that crashed with other mods; the
hole is 1,000 blocks wide whatever an old config says; a ring of mountains in the open sea surrounds it; and
the town of Orth now runs all round the hole in six quarters (`/abysse ring` lists them, `/abysse ring <quarter>`
goes there; `/abysse orth <square|platform|tunnel|port|guild|market|museum|forge|inn|orphanage|mill|harbour>`).

This build: 1 km hole, route network (8 trails merging into 4, 2, then 1), curse of the Abyss (phase 4),
layers 1–4 dressed (phase 5), and phase 6:
- layer 5: the Sea of Corpses (still water that drags swimmers to death, sinks boats, tears placed blocks
  away) and the Ido Front with its warning book and the elevator down to layer 6 (white whistle needed:
  `/abysse whistle`);
- layer 6: the ruined capital, 39 terraces from 13,050 m to 15,500 m with monumental stairs, spiral
  towers, sewers, fallen towers, explorers' camps and relic chests (`/abysse city [terrace]`);
- the living city « le Fanal » on terrace 19 (`/abysse village`): ten Narehate dwellers with their own
  bodies who work by day and sleep at night, talk (right-click, then click the choices in the chat),
  barter (amethyst and echo shards, bones; gold is worthless) and ask for six errands. Hitting, robbing,
  breaking or killing gets you banished and hunted by the gatekeeper (`/abysse cure` pardons).

Phase 7: creatures and bosses in every layer (they spawn by themselves around the player; bosses find you
in their depth band, or `/abysse boss <1-7>`; `/abysse boss reset` lets defeated bosses hunt you again):
- layer 1: Hammerbeak, Silkfang, boss Silkfang Matriarch;
- layer 2: Corpse-Weeper (repeats what players said), Inbyo, boss Weeper Mother;
- layer 3: Madokajack (also the shaft predator), Neritantan, Amakagame, boss Crimson Splitjaw;
- layer 4: Shroombear, Amaranthine Deceptor, Kazura Squid, boss Orb Piercer;
- layer 5: Gravefin, Glimmerbell, boss Tidebound Sentinel (on the Ido Front);
- layer 6: Stray Narehate, Prismscale (sends arrows back), boss Turbinid Dragon;
- layer 7: Still Watcher (moves only when nobody looks at it), Hollow Hound (blind, crouch to stay unheard),
  Mirage Weaver (copies of itself), final boss Heart of the Abyss (break its four nodes first, it sinks
  within reach after each volley, hide from its beam).

Phase 8: relics, whistles, gear and the town of Orth.
- Gear: depth meter (depth, layer and ascent, red when the curse is near), headlamp (light on the head),
  ice pick (hold it against a wall to slide down slowly), grappling hook, explorer's notebook
  (creatures met and relics found).
- 15 relics with their own powers, graded 4 to 1 plus one special; found in the explorers' caches of the
  route caves (`/abysse cache` lists the nearest), the ruins and on the bosses.
- Orth (`/abysse orth`, or `/abysse orth platform|pier|guild_master|appraiser|curator|smith|innkeeper|matron|miller|harbour_master`):
  the town of the divers on the island against the inner cliff: tiers, stairs and footbridges, guild with its
  bell tower, relic market, museum (relics in sealed frames), forge, inn, orphanage, houses, two windmills, a
  harbour with its pier and the descent platform over the void. Eight citizens: right-click to talk, then
  click the choices in the chat.
- Whistles: register with the guild master (red whistle), bring back 5 relics (blue), defeat the boss of
  layer 2 (moon), 4 (black), 5 (white: the elevator answers). A whistle never stops you: it opens trades
  (the guild master equips you according to your rank, the relic market buys every relic and sells to blue
  whistles), rumours at the inn and errands. `/abysse rank <player> [rank]` sets a rank.
- Config `spawnAtOrth` (abysse-startup.toml, off by default): new players start on the square of Orth and
  come back there when they die without a bed.

Version 1.0.0: creative tab « Abysse » with every item and spawn eggs for every creature, boss, Narehate dweller and
citizen of Orth. Memory: at least 8 GB for a dedicated server, 10–12 GB in solo.
