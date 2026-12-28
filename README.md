# Dodge Roll (Fabric, Minecraft 26.3)

Press R to roll (rebindable under Controls). I-frames for 0.6 s, cooldown 3 s.

## Build (JDK 25 required)
1. With Gradle installed: `gradle wrapper --gradle-version 9.6.0`
   (or copy gradlew, gradlew.bat and gradle/ from the Fabric example mod).
2. `./gradlew build`  (Windows: `gradlew.bat build`)
3. Put build/libs/dodgeroll-1.0.0.jar and Fabric API in your mods folder.

Test in-game with `./gradlew runClient`. On a server, install it on both sides.

Tuning: ROLL_TICKS / COOLDOWN_TICKS in DodgeRoll.java, SPEED in DodgeRollClient.java.
