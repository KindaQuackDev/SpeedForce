# SpeedForce

Speedster powers for Minecraft (NeoForge 1.21.1). Use a **Philosopher's Stone** to bond with the Speed Force for
good: super speed up to Mach 3, lightning that crackles off you and streams along your wake, and cinematic camera,
screen and sound effects. The stone's power is Savitar's: white lightning with a faint blue tint.

## Playing

| Key (default) | Action |
|---|---|
| **V** | Toggle super speed |
| **G** | Speed level up (hold to sweep) |
| **B** | Speed level down (hold to sweep) |
| **H** | Phase (hold, any lightning colour): pass horizontally through walls, vibrating while inside them. Floors and ceilings still stop you |
| **J** | Toggle Idle Vibration (red only, on by default): vibrate while standing still |

All keys are rebindable under *Controls → SpeedForce*.

**Getting powers** (permanent, kept through death). Each origin gives its own lightning colour:
- **Philosopher's Stone** (white / Savitar lightning): use (right-click) it; it is consumed. Creative tab,
  `/give @s speedforce:philosophers_stone`, or craft it (temporary recipe, unlocked by picking up a dragon egg):
  a **dragon egg in the centre**, surrounded in any order by a netherite ingot, diamond, emerald, amethyst shard, echo
  shard, nether star, prismarine crystals and a heart of the sea.
- **Struck by lightning** (yellow lightning): get hit by lightning while you have **at least 3 potion effects** active.

**Velocity 9:** a drinkable vial of red serum. Brew it in a brewing stand from a **Potion of Swiftness II** (strong
swiftness, not the plain or long one) and an **echo shard**. Drinking it:
- if you already have the Speed Force for good, your lightning turns blue;
- otherwise you get **temporary** speed powers with blue lightning, already powered up, for **5 minutes per vial**.
  Another vial while they last adds 5 more minutes on top of what's left. When the time runs out the powers fade.
  Gaining powers for real (Philosopher's Stone or lightning strike) while on Velocity 9 makes them permanent. Dying
  ends temporary powers.
- **every dose hurts more than the last:** a quarter of your max health plus half a heart for each earlier dose, with
  or without powers, until it kills you ("<player> overdosed"). The count resets when you die.

**Speed levels:** 44 fine-grained levels from 8 m/s up to **Mach 3** (1029 m/s): ~14% steps up to **Mach 1**
(level 30, 343 m/s), then **Mach 2** (level 38) and **Mach 3** (level 44). Only the Mach levels have titles. Servers
can cap the top level in `config/speedforce-common.toml`.

While powered: step up full blocks, take reduced fall damage and attack faster. At **80 m/s or more** you run across
water, and across lava too if you have **Fire Resistance**; jumping or falling onto it at speed lands you on the
surface. Each Mach barrier you break sets off a sonic boom. Super speed burns extra hunger.

At the highest levels you will outrun chunk loading; the world ahead catches up when you slow down.

**Operator commands:** `/speedforce give <player|@s> [colour]` grants speed powers to one player (default `white`;
selectors like `@a`, `@e`, `@p` and `@r` are refused); `/speedforce color <colour> [players]` changes lightning colour (`white`, `orange`, `yellow`,
`red`, `pure_white`, `black`, `purple`, `blue`, the mixed `purple_orange` and `purple_red`, or `wind` for no
lightning at all);
`/speedforce level <1-44> [players]` sets the speed level; `/speedforce revoke [players]` removes powers (handy for
re-testing the stone).

### Effects
- Lightning trail and body arcs, drawn for every speedster you can see. Each speedster has a signature: white with a
  faint blue tint (Savitar, from the Philosopher's Stone), yellow (lightning strike), blue (Velocity 9), orange,
  red, pure white, purple, black (dark bolts with a white
  outline), or wind (no lightning, just air streaks). Mixed colours (purple & orange, purple & red) alternate
  bolt palettes. Red and purple & red speedsters get glowing red eyes, and red speedsters vibrate while standing
  still (toggle with J); only blue speedsters have lightning crackling over their
  body (erratically, while standing still)
- Radial motion blur with chromatic fringing and edge glow, radial speed lines, FOV widening, camera shake and
  lean into turns
- Sonic booms (sound, lightning burst and camera punch) at Mach 1, 2 and 3
- Speed gauge: a slim vertical bar on the right edge (live speed, linear up to Mach 3 with M1/M2/M3 marks, a notch for
  the selected level, m/s readout underneath); level changes and Mach barriers show on the action bar
- Speed-modulated energy/wind loops plus power-up, power-down, gear-shift and crackle sounds

Every visual can be turned down or off in *Mods → SpeedForce → Config* (client settings).

## Developing

```bash
./gradlew build                          # jar -> build/libs/
./gradlew runClient                      # dev client
./gradlew runClient -PquickPlay="New World"   # boot straight into an existing dev world
```

**Testing with C2ME (recommended for top speeds):** C2ME 0.4 for 1.21.1 (including its OpenCL module) is compiled for
**Java 25** and crashes on startup under Java 21 (`UnsupportedClassVersionError`, class file version 69). SpeedForce
itself targets Java 21 but runs fine on 25. In a launcher, point the instance at a Java 25 runtime (Prism: Edit →
Settings → Java → Java Executable, and tick *Skip Java compatibility checks*). For the dev client, drop the jars in
`run/mods` and run on Java 25:

```bash
./gradlew runClient -PrunJavaVersion=25 -Porg.gradle.java.installations.paths=<path to a Java 25 install>
```

- `src/main/java/com/speedforce/power`: server-authoritative state (`SpeedData` attachment), levels, attribute logic
- `src/main/java/com/speedforce/network`: control (C→S) and state replication (S→C) payloads
- `src/main/java/com/speedforce/client`: keybinds, `fx/` (lightning, camera, HUD, post effect), `render/`, `sound/`
- `src/main/java/com/speedforce/mixin`: water running, relaxed "moved too quickly" check for speedsters
- `tools/gen_sounds.py`, `tools/gen_stone.py`, `tools/gen_velocity9.py`: reproducible generators for the sound
  effects and the 32x32 item textures

**Adding a lightning colour:** append an entry to `power/LightningColor` (core / body / glow RGB). The renderer,
particles, HUD and screen tint all read from it; `SpeedData.color` is saved and synced per player, and each power
source grants its own colour (stone → `WHITE`, lightning strike → `YELLOW`, Velocity 9 → `BLUE`).
