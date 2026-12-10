# Abysse

A NeoForge mod for Minecraft 26.3: a chasm 1,000 blocks wide and 20,000 blocks deep in the middle of the
ocean, inspired by the world of *Made in Abyss*. Every creature, place and text is an original design.

## Install
- Minecraft **26.3**, NeoForge **26.3.0.119** or later, Java 25.
- Put `abysse-<version>.jar` and **GeckoLib** (`geckolib-neoforge-26.3`, 5.5.7 or later) in the `mods` folder,
  on the client and on the server.
- Create a **new world** with a normal world type (Default, Large Biomes or Amplified). Existing worlds do not
  get the Abyss.

### Memory
The overworld reaches down to Y -2032, and the Abyss continues in five more dimensions, so every chunk costs
about six times the memory of a vanilla chunk, everywhere in the world.
- Dedicated server: at least **8 GB** of heap (`-Xmx8G`).
- Solo (client and integrated server share the heap): **10–12 GB** (`-Xmx10G` or more in the launcher).

## What is in it
- The Abyss: an island ring around the hole, 7 layers from the cliffs to the bottom, each with its own rock,
  plants, light, fog and sounds; 8 trails from the island that merge on the way down, camps every ~400 m.
- The rules of the descent: no flight, a deadly free fall, a pressure reserve, and the curse: climbing back
  up costs hearts, then worse, and from layer 6 there is no way back.
- The Sea of Corpses and the Ido Front (layer 5), its elevator to layer 6, the ruined capital (layer 6) and the
  living city « le Fanal » of the Narehates.
- 24 creatures and 7 bosses, 15 relics, the explorers' gear, the whistles of the guild and the town of Orth on
  the island with its citizens, trades, rumours and errands.
- A creative tab « Abysse » with every item and a spawn egg for every creature, dweller and citizen.

## Commands (operators)
`/abysse locate | tp <depth> | trail <1-8> | city [terrace] | village | orth [place] | boss <layer> | cure | whistle |
rank <players> [rank] | curse on|off`, plus `info`, `seams`, `survey`, `map`, `front`, `cache`, `boss reset`.

## Configuration
`config/abysse-startup.toml` (hole radius, centre, descent, curse, spawn at Orth) and `abysse-client.toml`
(reduced curse visuals for accessibility; the cursed hearts stay).

## Building
```bash
./gradlew build    # jar in build/libs, unit tests
```
