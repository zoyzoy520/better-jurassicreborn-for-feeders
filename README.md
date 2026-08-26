# JR Tame All — Easier Taming Add-on for Jurassic Reborn

[简体中文](README.zh.md) | [**English**](README.md)

A NeoForge 1.21.1 add-on mod (implemented via Mixins) that makes the dinosaurs of [Jurassic Reborn](https://modrinth.com/mod/jurassic-reborn) 1.3.44 **easier to tame, maintain, and ride** — unlocking the hatch-imprinting (taming) system and owner-defense for all ~109 species, and adding a Taming Stick, frozen metabolism, animal peace rules, and a complete riding system. It does not modify the original mod jar; just drop it into the mods folder alongside the original mod.

> **Copyright notice**: this mod is an **unofficial** third-party add-on with no affiliation to the Jurassic Reborn Team. This repository does not contain or redistribute any code or assets of Jurassic Reborn (which is licensed under All Rights Reserved, © Jurassic Reborn Team); obtain the original Jurassic Reborn from official sources yourself. See [NOTICE.md](NOTICE.md) for details. This mod's own code is released under the [MIT](LICENSE) license.

## Feature Overview (by version)

### 1.0.0 — Full-species taming unlock + peace rules

- **Hatch imprinting for all species**: all ~109 species (including the ~40 originally disabled species such as Tyrannosaurus, Spinosaurus, Giganotosaurus, etc.) can be tamed at hatching; sneak-hatching still does not imprint (preserves the original design).
- **Owner defense for all species**: registers DefendOwnerAI / AssistOwnerAI (only active when the dino has an owner and is in "follow" mode).
- **Peace rules** (`PeaceTargetMixin`, the single choke point that intercepts all dinosaur attack targets):
  - Tamed dinosaurs never attack players (any player) or other tamed dinosaurs (any owner);
  - Flying dinosaurs (FlyingDinosaurEntity) never attack each other (wild or tamed);
  - Marine creatures (`isMarineCreature()`) never attack each other (wild or tamed).

### 1.1.0 — Taming Stick + machine & fossil boosts

- **Taming Stick**: a new item in the vanilla Tools creative tab; right-click any wild dinosaur to force it to imprint (keeps its current growth stage; no crafting recipe).
- **Fossil Grinder**: ×5 speed; soft-tissue extraction success ×5 (1/6 → 5/6).
- **Hatchery**: ×10 incubation speed.
- **Embryo Machine**: ×10 embryo growth speed.
- **Fossil extraction always succeeds**: soft-tissue/plant extraction success ×5 for fossil eggs, petrified wood, and plant fossils (1/3, 1/4, 1/4, clamped to guaranteed success when exceeding 100%).

### 1.2.0 — Frozen metabolism

- **Tamed dinosaurs need no food or water**: energy and moisture are maxed out every tick (metabolic consumption disabled); vitality drain from mating is likewise refilled on the next tick.

### 1.3.0 — Riding system

- **Pig-style riding**: right-click an adult (>75% growth) tamed dinosaur holding a carrot on a stick to mount; hold sneak to dismount.
- **Ground riding**: direction turning, auto-climb up stairs.
- **Marine riding**: pitch to dive/ascend (aquatic dinosaurs must be mounted in water).
- **Flying riding**: jump to take off, pitch to climb/dive.
- **Pure mount mode**: while ridden, the dinosaur does not fight, sleep, or sit.
- **Per-species seat offset**: hand-tuned seat position per species so the rider sits properly.
- The Taming Stick texture was updated to a T shape.

### 1.4.0 — Mounted attack, sprint stamina & survival tweaks

- **Middle-mouse attack**: while riding, middle mouse (rebindable) makes the dinosaur attack the target under your crosshair.
- **Uses JR's own attack**: animation, sound and damage all come from JR itself (per-species damage). The hit gate is a cone area attack: everything inside a forward cone anchored at the dino (radius 8 blocks, ~90 deg full angle, 5-block height tolerance) takes the species' attack damage - no line-of-sight/wall check, it sweeps everything in front. The cone is evaluated server-side (authoritative positions) from the rider's crosshair direction shipped by the client. JR's melee body-gate is deliberately skipped because it only passes when the target already touches the dino (JR's AI closes the distance first); while riding the crosshair is the range-defining tool.
- **Whiffs count too**: a miss (no target or out of melee range) still plays the attack animation and sound and starts the cooldown.
- **Riding HUD, two bars** (left-aligned above the jump charge bar, both 80px wide):
  - **Sprint stamina bar** (yellow gradient + lightning icon): always visible while riding; drains 1/tick while sprinting (MAX 160, ~8 s to empty); the last point FORCES the mount back to walking; refills at the same rate when not sprinting, and sprinting only (re)starts once the bar is full again (a manual mid-sprint stop counts too).
  - **Cooldown bar** (paw icon, green → yellow → red): shortened to 80px, sitting directly above the stamina bar, shown only during cooldown.
- **Creative pick-block disabled while riding**: in creative mode the middle-mouse pick-block against the crosshair is cancelled while riding a dinosaur (the attack wins); survival-mode picking is left untouched.
- **Fall-damage threshold 6 blocks**: all dinosaurs (including flyers) take no fall damage from drops below 6 blocks; at 6+ blocks vanilla-style damage begins (1 per block above 6, subject to the species' fall-damage multiplier), and vanilla fall-immunity mechanics still apply.
- **Frozen-metabolism toggle**: `config/jr_tame_all-common.toml` gains `frozenMetabolism` (default `true`, the 1.2.0 behavior: tamed dinosaurs never get hungry/thirsty); set to `false` to disable the feature — tamed dinosaurs revert to the original JR metabolism (they get hungry and thirsty again). Applies after a game restart.

## How it works

Jurassic Reborn has a built-in "hatch imprinting" taming system: right-clicking an egg to hatch it (not sneaking) calls `DinosaurEntity.setOwner(player)` to tame it, and afterwards you can right-click with an empty hand to open the command GUI (wander/follow/sit). The only gate is the species config class `Dinosaur.isImprintable()`, which is set to false in the constructors of ~40 species (Tyrannosaurus, Spinosaurus, Giganotosaurus, etc.).

This mod uses two Mixins (`@ModifyReturnValue`, from the MixinExtras bundled with NeoForge) to force the two getters of the base class `net.vit.jurassicreborn.common.entities.Dinosaurs.Dinosaur` to return true:

- `isImprintable()` → true: all species can imprint at hatching
- `shouldDefendOwner()` → true: all species register DefendOwnerAI / AssistOwnerAI (only active when the dino has an owner and is in "follow" mode)

The remaining features (Taming Stick, peace rules, metabolism, riding) are implemented through their own Mixins and item classes; see `src/main/java/net/example/jrtameall/`.

## Installation (for playing)

Put all of the following files into the mods folder (Minecraft 1.21.1 + NeoForge ≥21.1.238):

- `jrtameall-1.4.0.jar` (this mod; from GitHub Releases)
- `jurassicreborn-1.3.44.jar` (the base mod)
- `citadel-2.7.0-1.21.1.jar` (dependency declared by the base mod)
- `geckolib-neoforge-1.21.1-4.9.2.jar` (not declared by the base mod but actually required)
- `jei-1.21.1-neoforge-19.44.0.403.jar` (optional; declared by the base mod with `mandatory=false`, but still checked on some load paths)

## Building

```bash
# Requires: local JDK 17 (to start Gradle); Gradle will auto-download Temurin 21 as the toolchain
# maven.neoforged.net needs a local proxy (already configured in gradle.properties as 127.0.0.1:7892)
JAVA_HOME="C:\Users\Mzdb\.jdks\ms-17.0.19" ./gradlew build
# Output: build/libs/jrtameall-1.4.0.jar (~75KB, this mod's code only)
```

Dev run: `./gradlew runClient` (put mods in `run/mods/`).

## In-game verification checklist

1. **Taming unlock**: /give a fossil egg (e.g. Tyrannosaurus) → right-click to hatch (not sneaking) → taming message in chat → right-click with an empty hand to open the command GUI
2. **Taming Stick**: from the creative Tools tab → right-click a wild dinosaur → imprints immediately
3. **Peace rules**: tamed dinosaurs don't attack players and don't fight back when attacked by other dinosaurs (non-hostile target)
4. **Defense**: with a tamed dino in follow mode, attack it with a hostile mob → the dino fights back
5. **Metabolism**: a tame dinosaur's hunger/moisture bars stay full with no feeding
6. **Riding**: adult tamed dino + carrot on a stick → test ground/marine/flying per species
7. **Negative**: sneak + right-click to hatch → no taming message; untamed dinos can't be mounted
8. **Regression**: originally tameable species (e.g. Triceratops) behave as before
9. **Mounted attack**: while riding, middle-click toward a target → everything inside the forward cone (radius 8 blocks, ~90 deg) takes the species' attack damage, the attack animation and sound play, and a cooldown bar appears above the hearts and drains; empty cone → whiff (animation + sound + cooldown, no damage); clicks during the cooldown do nothing; dismounting hides the bar
10. **Riding HUD**: two parallel 80px bars above the jump charge bar — the always-visible yellow sprint stamina bar (lightning icon) and the cooldown bar (paw icon, only while cooling); sprinting drains the stamina bar to empty in ~8 s and forces a walk; it refills when not sprinting and sprinting is locked until full; in creative mode middle-click no longer pick-blocks while riding (survival picking works)
11. **Fall threshold**: drop a dino from below 6 blocks → no damage; from 6+ blocks (e.g. 8) fall damage starts (roughly 1 per block above 6, subject to the species multiplier)
12. **Metabolism toggle**: with the default config a tamed dino's hunger/water stay maxed (as in 1.2.0); set `frozenMetabolism` to `false` in `config/jr_tame_all-common.toml` and restart → the dino drains hunger/thirst again (original JR behavior)

## Risks & fallbacks

- If JR updates and changes the getters: `defaultRequire: 1` will crash (fail loud, not silently); mods.toml already hard-locks JR to `[1.3.44,1.3.45)`.
- Fallback plan: `src/main/java/net/example/jrtameall/mixin/DinosaurEntityMixin.java` (commented out; see the file header for how to enable).
