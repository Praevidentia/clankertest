# Dodge Roll (Fabric, Minecraft 26.3)

Press R to roll (rebindable under Controls). The camera somersaults in first person. I-frames for 0.6 s, cooldown 3 s.

## Build (JDK 25 required)
1. With Gradle installed: `gradle wrapper --gradle-version 9.6.0`
   (or copy gradlew, gradlew.bat and gradle/ from the Fabric example mod).
2. `./gradlew build`  (Windows: `gradlew.bat build`)
3. Put build/libs/dodgeroll-1.0.8.jar and Fabric API in your mods folder.

Test in-game with `./gradlew runClient`. On a server, install it on both sides.

Tuning: ROLL_TICKS / COOLDOWN_TICKS in DodgeRoll.java, SPEED in DodgeRollClient.java.

## Wall run
Hold jump next to a wall while airborne (2 s max). Let go to launch away. The same side cannot be reused until you land or use a different one.

## Landing roll
Press R just as you land from a 4-15 block fall to roll and take no fall damage (needs the roll off cooldown).

## Parry
Holding a sword and no shield, right-click just before a projectile hits you to send it back.

## Parium
2 emeralds + 2 diamonds (shapeless) = Parium. Sword: 2 Parium above a stick. Parrying with it hits the shooter instantly.

## Block of Parium
9 Parium. Moving projectiles within 3 blocks vanish and hit whoever fired them.

Parrying costs a sword 3 durability (Parium Sword: 1). Blocks of Parium show a green forcefield.

## Chorus trees
Generate in newly explored End highlands and midlands. Test with /place feature dodgeroll:chorus_tree while on end stone.

## Finisher
Hit a mob or player 3+ times with a weapon, get it to half health, then kill it with an axe crit. Press G with an axe, sword, spear, trident, mace, bow or crossbow to finish it (+20% XP, 30% chance of extra loot) or left-click to kill it. Wall running now lasts 3 s.

Also: Chorus Wood, stripped log and wood (use an axe), door and trapdoor.

## Void Crystals
New End chunks have cracked undersides and floating End Stone holding rare Void Crystal Ore (diamond pickaxe). 9 crystals make a block, and Parium and Void Crystal blocks can be turned back into 9.

## End Wastelands
New End biome (/locate biome dodgeroll:end_wastelands): Void Sludge, grimslate boulders, sludge spikes, more chorus trees, endermites only. Extra islands generate high and low in the outer End.

Also: floating obsidian high in the End, Chorus Buds (plant in Void Sludge), and rare Mega Chorus Trees (/place feature dodgeroll:mega_chorus_tree).

## Latest
Chorus Meal fully grows plants. Chorus Roots are climbable (they prick). Decimator: hold 2/4/6 s, one Void Crystal per shot.
Overcharged Void Crystal: full 6 s charge, 50 hearts, explosion and fire, 60 s cooldown.
Lone End Ships (/place feature dodgeroll:end_ship) and the Void Pickaxe.
Sapphires (below Y 21), sapphire helmets, sinking Endermen, spike crafting.
Glowing eyes appear at night after 3 days without sleep.
Fairy circles (/place feature dodgeroll:fairy_circle). Sapphires: deeper is better, 3x in lush caves.
Cursed totem poles (/place feature dodgeroll:totem_pole).
