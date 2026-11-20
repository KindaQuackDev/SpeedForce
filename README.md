# SpeedForce

Speedster powers for Minecraft (NeoForge 1.21.1). Use a **Philosopher's Stone** to bond with the Speed Force for
good: super speed up to Mach 3, orange lightning that crackles off you and streams along your wake, and cinematic
camera, screen and sound effects.

## Playing

| Key (default) | Action |
|---|---|
| **V** | Toggle super speed |
| **G** | Speed level up (hold to sweep) |
| **B** | Speed level down (hold to sweep) |

All keys are rebindable under *Controls → SpeedForce*.

**Getting powers:** use (right-click) a **Philosopher's Stone**. It is consumed and bonds you to the Speed Force
permanently: the powers survive death and need no item afterwards. Get the stone from the *SpeedForce* creative tab,
`/give @s speedforce:philosophers_stone`, or craft it:

```
[redstone block] [lightning rod] [redstone block]
[glowstone dust] [   diamond   ] [glowstone dust]
[redstone block] [glowstone dust] [redstone block]
```

**Speed levels:** 44 fine-grained levels from 8 m/s up to **Mach 3** (1029 m/s): ~14% steps up to **Mach 1**
(level 30, 343 m/s), then **Mach 2** (level 38) and **Mach 3** (level 44). Only the Mach levels have titles. Servers
can cap the top level in `config/speedforce-common.toml`.

While powered: step up full blocks, take reduced fall damage and attack faster. At **200 m/s or more** you run across
water. At **supersonic speed** (Mach 1+), hostile mobs you run through take **50 damage** and are flung aside. Each
Mach barrier you break sets off a sonic boom. Super speed burns extra hunger.

At the highest levels you will outrun chunk loading; the world ahead catches up when you slow down.

### Effects
- Orange lightning trail and body arcs (three-layer additive ribbons, drawn for every speedster you can see)
- Radial motion blur with chromatic fringing and edge glow, radial speed lines, FOV widening, camera shake and
  lean into turns
- Sonic booms (shock ring, flash, camera punch and a MACH banner) at Mach 1, 2 and 3
- Ground debris, water spray, embers and sparks
- Speedometer HUD, level-shift banner, and speed-modulated energy/wind loops plus power-up, power-down, gear-shift and
  crackle sounds

Every visual can be turned down or off in *Mods → SpeedForce → Config* (client settings).

## Developing

```bash
./gradlew build                          # jar -> build/libs/
./gradlew runClient                      # dev client
./gradlew runClient -PquickPlay="New World"   # boot straight into an existing dev world
```

- `src/main/java/com/speedforce/power`: server-authoritative state (`SpeedData` attachment), levels, attribute logic
- `src/main/java/com/speedforce/network`: control (C→S) and state replication (S→C) payloads
- `src/main/java/com/speedforce/client`: keybinds, `fx/` (lightning, camera, HUD, post effect), `render/`, `sound/`
- `src/main/java/com/speedforce/mixin`: water running, relaxed "moved too quickly" check for speedsters
- `tools/gen_sounds.py`, `tools/gen_textures.py`: reproducible generators for the sound effects and stone texture

**Adding a lightning colour:** add an entry to `power/LightningColor` (core / body / glow RGB). The renderer,
particles, HUD and screen tint all read from it; `SpeedData.color` is already saved and synced per player.
