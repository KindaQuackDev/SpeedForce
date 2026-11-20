# SpeedForce

Speedster powers for Minecraft (NeoForge 1.21.1). Carry the **Philosopher's Stone** to tap into the Speed Force:
quantized super speed, orange lightning that crackles off you and streams along your wake, and cinematic camera,
screen and sound effects.

## Playing

| Key (default) | Action |
|---|---|
| **V** | Toggle super speed (or right-click the stone) |
| **G** | Speed level up |
| **B** | Speed level down |

All keys are rebindable under *Controls → SpeedForce*. The stone must be somewhere in your inventory.

**Getting the stone:** creative tab *SpeedForce*, `/give @s speedforce:philosophers_stone`, or craft it:

```
[redstone block] [lightning rod] [redstone block]
[glowstone dust] [   diamond   ] [glowstone dust]
[redstone block] [glowstone dust] [redstone block]
```

**Speed levels** (multiplier on movement speed; sprinting ≈ 5.6 m/s): Jog 1.5×, Run 2×, Sprint 3×, Blur 4.5×, Streak 6.5×,
Flash Step 9×, Supersonic 12×, Hypersonic 16×, Lightning 21×, Speed Force 27× (~540 km/h). Tunable in
`config/speedforce-common.toml`.

While powered: step up full blocks, take reduced fall damage, attack faster, and sprint across water from level 3.
Super speed burns a little extra hunger.

### Effects
- Orange lightning trail and body arcs (three-layer additive ribbons, drawn for every speedster you can see)
- Radial motion blur with chromatic fringing and edge glow, radial speed lines, FOV widening, camera shake and
  lean into turns
- Sonic boom (shock ring, flash and camera punch) when you break ~60 m/s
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
