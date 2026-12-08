# Glacite Helper (Fabric, Minecraft 26.3)

## Build the jar
**On GitHub (nothing to install):** create a repository, upload everything in this folder
(make sure `.github/workflows/build.yml` is included), open **Actions**, and when the build
finishes download **glacite-helper-jar**.

**On your PC:** install JDK 25, then run `gradlew.bat build` (Windows) or `./gradlew build`.
The jar appears in `build/libs/`.

Put the jar in your `mods` folder along with Fabric API for 26.3.
If the build fails, copy the red error lines back to Claude.

## Commands
| Command | Does |
|---|---|
| `/gm upgrades` | Cheapest next HotM levels per powder, and best speed/fortune value |
| `/gm key <key>` | Hypixel API key from developer.hypixel.net (optional) |
| `/gm toggle corpses\|walls\|commissions\|waypoints\|profit` | Turn features on or off |
| `/gm move commissions\|profit <x> <y>` | Move an overlay |
| `/gm reset` | Reset the profit session |

Without a key, open `/hotm` and scroll through it once; levels are read from the menu.

## Setup in game
Turn on the **Commissions** and **Powders** tab-list widgets (`/widget`), and sack notifications
for profit tracking.

## Limits
- Profit counts sack gains and corpse loot (minus key cost). Drops that stay in your inventory
  are not counted. Items without a price count as zero.
- Powder upgrades only: no gear, gemstone, pet or perk-unlock (token) suggestions.
- Corpses are marked after you have line of sight. `walls` shows unseen ones, which Hypixel
  disallows and can get you banned. Hypixel's rules also disallow other things mods commonly do,
  so any gameplay mod is at your own risk.

Data: HotM formulas and item names from NotEnoughUpdates-REPO; corpse IDs and gemstone
coordinates as used by Skyblocker.
