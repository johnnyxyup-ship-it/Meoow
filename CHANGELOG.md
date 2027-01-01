# Changelog

## 1.8.0-dev (still not compiled or run by the author)
* **Fixed - Godforged slashes, Azure meteors and Tempest models never appeared:** the 1.7.0 edits to those three ability files had not been saved. They are in now (Godforged 2: 28 damage per punch, 40 slam).
* **Mirage copies:** player walk/sprint speed (they were using the mannequin's 0.7 base speed), a player's attack rhythm and weapon damage, always 20 HP (no Health Boost / Absorption).
* **Removed** the 3D model of Crimson 2 and of Vitalis 2 (their normal effects are unchanged).
* **Chronos 2** now shows two small hourglasses floating around the caster for 4 seconds; **Chronos 1** keeps the grand clock (the old particle clock under it is gone).
* **Spell-like 3D effects:** casting circles, overshoot easing, mote ribbons, burst finales, accelerating clock hands, ribbons on meteors, spears and the dragon.
* **New Mirage and Kragon gem icons** (a cracked silver mirror with ghost copies; a dragon's eye with horns, fangs and embers).

## 1.7.0-dev (still not compiled or run by the author)
* **Fixed - The Last Shogun looked like scattered sprites:** the bone transforms mixed model pixels with display-entity block units (everything was 16 times too small). Fixed.
* **3D models trimmed to the abilities you listed**, and every one of them redesigned (smoother, curved, built from many thin parts). Godforged 2 now slashes (28 damage per punch, 40 for the slam), Azure 2 and Tempest 2 are tracking strikes with 3D meteors / lightning spears, Chronos 1 is a grand clock, Kragon 1 is clamping dragon jaws and Kragon 2 is a flying mini dragon (the tower is gone).
* **Mirage copies rewritten:** armour, weapon and potion effects copied, real physics with jumping, critical hits, the owner's health, can be hit and die (no drops), real skin, mirror-shatter effects.
* **Boss attacks** (Last Shogun and First Forgemaster) now use 3D models (swords, crescents, hammers, anvils, jaws, sigils, floor decals) with far fewer particles.
* `tools/` holds the generators for the models and the Shogun rig.

## 1.6.0-dev (still not compiled or run by the author)
* **Fixed - Mirage:** Phantom Dominion's copies fought and popped each other (enemy targeting did not skip decoys). Fixed; copies now also carry the caster's real skin textures.
* **Fixed - Shogun's Oath** is now handled by a use-item event, so right-click always turns it into the Shogun Blade.
* **Fixed - Shogun Blade vs gems:** G / H always use your gem; the blade has its own keys **R / V**. Without any gem G / H fall back to the blade.
* **Fixed - dropped gems** never despawn, cannot be burnt, blown up or struck, glow so they can be found, and are lifted back out of the void.
* **Dominion:** Piglin Legion now creates and initialises the brutes the vanilla way, reports any error to the player and the log, and warns if the brutes vanish right after spawning.
* **New:** `/godforged recipe [gem]` (everyone) lists the ritual ingredients of every gem.
* **New:** 3D models and animated props for every gem ability and the blade (display entities, no client code).
* **New:** the Shogun Blade is a real 3D katana model.
* **New:** The Last Shogun uses your `crimson-shogun.bbmodel` (bone rig with your animations plus guard, exposed, parry and death animations I added).
* **The Shogun is much stronger:** 2600 health (+50 % per extra fighter), armour 22 / toughness 14, damage 20, faster pacing, 4-6 hit combos, new Cleave (leap slam) and Flurry (blink cuts), faster in phase 3. Existing config files are migrated to the new defaults once.

## 1.5.0-dev (work in progress - NOT compiled or run anywhere yet)
* **Divine Registry**: world-wide uniqueness for every gem (claim, reserve, release, serial numbers, counterfeit and duplicate removal). Gems always drop on death, even with keepInventory, and are never re-issued. A destroyed gem frees its slot. Gems resist explosions.
* **Forgemaster's Core** is one physical item per encounter; its menu locks gems that are already claimed.
* **Divine Rituals**: a ritual altar (Ritual Core block, gold and chiseled quartz pattern) manifests a gem over 10 minutes with global coordinate broadcasts and a first-to-claim race. Every gem has its own ingredients.
* **Two new gems**: MIRAGE (Phantom Dominion, Reality Break, 20% evade) and KRAGON (Karnage, World's End, freeze resistance).
* **Shogun Blade** item with Drawing Cut, Crimson Tempest, Bloodthirst and shield stun.
* **The Last Shogun** (first pass): open-world duel boss, 3 phases, telegraphed combo, dash, slash waves and blade rain, an afterimage blink in phase 3, and a parry stance that punishes melee and reflects projectiles until the guard breaks. Dies into **Shogun's Oath** (right-click to receive the Shogun Blade). Summon with `/godforged boss summon shogun`, remove with `/godforged boss despawn shogun`. Uses a vanilla humanoid model with a custom skin for now.
* Phase 3 **shadow clones** (afterimage strikes) for the Shogun. New command `/godforged item blade|oath <player>`.
* Decision: the Shogun Blade has no ritual because rituals are tied to unique registry gems; the Oath is its source.
* Not done yet: a bespoke Shogun model and custom boss sounds.
* Commands added: `/godforged registry`, `release`, `core give`, `ritual status|start|cancel`.

## 1.4.0
* **Origin Forge is unbreakable** during the encounter (players, explosions, other mods, the Cataclysm gem's carving); players can still build in it. Damaged arena blocks are restored automatically.
* **Orbital Strike Cannon**: all 57 TNT now start stacked in the centre and fan out into the four circular rings as they fall; each still blows 0.5 s after it touches the ground.
* **Forgemaster's Core** is now the boss's only reward and is used by right-clicking it: a menu lists every gem and its abilities and you pick one. The crafting recipes were removed.
* **Two new gems**: UMBRA (Shadow Step, Eclipse, Night Vision + darkness Strength) and GLACIES (Absolute Zero, Blizzard, freeze immunity and a chilling aura). The gem count is now ten.

## 1.3.0
* **Boss model rebuilt** (about 200 cuboids, 256x256 textures): segmented torso, detailed head and crown, articulated arms with elbows and fingers, caged core, cape, tassets, energy tail, halo with rays, three runed rings, crystal clusters, wing blades. Per-attack poses; awakening, transition and death animations; armour that tears off between phases. New phase textures with bevelled armour tiles, rivets, runes and escalating cracks.
* **Boss attacks more detailed**: rotating rune sigils, fissures, claw marks, prism beams, accretion discs, inflow spirals, scorch lanes, falling streaks, progressive wall growth, targeting beams, pillar feed beams.
* **Boss defence**: invisible full iron armour (15 points) with Protection IV on every piece, configurable (`bossArmor`, `bossProtectionLevel`); flare effect where the barrier is struck.
* **Tempest**: Thunderclap now lasts 10 seconds (was 15).

## 1.2.0
* **New gem TEMPEST**: Thunderclap (15 s of armour-piercing cyan lightning on nearby entities), Heaven's Wrath (mark, then 5 heavy armour-piercing strikes with 15 s of debuffs), passive 20 % lightning on critical hits. Cyan jagged bolts, electric-blue rings, storm clouds, thunder.
* **New gem CHRONOS**: Temporal Prison (enemies in an area get 1 of every 3 ticks, so everything they do is slower), Rewind (return to your position of about 4 s ago and restore part of the recently lost health), passive Resistance II.
* **New boss: The First Forgemaster** with the Origin Forge arena, three phases, 13 attacks, transitions, boss bar, multiplayer scaling, per-player rewards, crash-safe arena cleanup, `/godforged boss ...` commands, a procedural model with three phase textures, and the Forgemaster's Core crafting item (8 recipes; gems crafted this way are attuned by right-click).
* **Dominion fixed**: brutes now actually fight and defend the owner (the brute brain was discarding the attack targets we assigned; they are now driven through ANGRY_AT) and cannot be removed by the despawn / Peaceful check.
* **Crimson Pursuit**: smoothed motion (ease-out climb, backward wind-up, ease-in dive), lock-on line, sword-draw slash arcs and a second crescent on impact.
* **Cataclysm**: both abilities play the item-break (rod snap) sound; Orbital Strike TNT keep exact circular rings while falling, land on real terrain, and blow 0.5 s after each one touches the ground.
* Config additions for the boss; new textures for Tempest, Chronos and the Forgemaster's Core.

## 1.1.1
* **Crash fix ("Ticking player" / `IllegalArgumentException: Bound must be positive`)**: 1.1.0 forced `LivingEntity.canGlide()` to return true (`LivingEntityMixin`) and set the real gliding flag so the elytra pose would show during Divine Ascension / Crimson Pursuit. Vanilla's glide tick then runs its elytra-wear step, which picks a random slot from the list of equipped gliders; with no elytra that list is empty, so `random.nextInt(0)` threw about one second into the flight. Removed `LivingEntityMixin`, the `gliding` flag and `Compat.setGliding`. The pose is now visual-only: `GlidePayload` -> `ClientGlide` sets a client-local flag. The server never glides the player.
* Removed every Glowing status effect from all abilities (Ascension captives, Heaven's Punishment targets, Event Horizon victims, Dominion summons). Existing summons lose their saved infinite Glowing on their next tick.

## 1.1.0
* Godforged: Divine Ascension uses the elytra flight pose with feathered wings; dragged entities take 6 damage per second; Heaven's Punishment strikes deal 15 (final slam 20).
* Crimson: Crimson Pursuit rebuilt (rise, auto-track, strike, relaunch, firework dive, dodge chance, elytra flight with flame wings); damage ramps 20 / 25 / 30 and stays at 30.
* Dominion: Piglin Brute spawning hardened (placement search, spawn verification and logging, Peaceful-difficulty exemption); Warden nerfed (300 HP, 18 damage, slower, 150 s cooldown); summons glow.
* Cataclysm: Orbital Strike Cannon has a fourth ring (57 TNT), all TNT fall together and detonate on the same tick for ~35 damage each; Stab Shot damage raised to 70 (centre) / 45 (edge); cooldowns reduced to 60 s and 90 s; wind-ups shortened.
* Vitalis: Health Boost III is now permanent while the gem is carried; Absorption II refills every 15 s (was 7 s); resurrection effects upgraded.
* New visual framework: compact server effect packets expanded client-side, low/medium/high quality, per-tick particle budget, shockwaves, implosions, slashes, debris, auras, cosmetic lightning, camera shake and FOV effects with `/gfx` settings, layered activation sounds, cooldown-ready chime.
* Redrawn gem textures with a distinct motif per gem (winged halo gem, horned demon eye, galaxy orb, heart emerald, crowned amethyst, lava obsidian).

## 1.0.0
* Initial release: six gems (GODFORGED, CRIMSON, AZURE VOID, VITALIS, DOMINION, CATACLYSM) with passives and two abilities each.
* Server-authoritative ability pipeline: ownership, cooldowns (persisted + synced), packet-spam guard, exclusive-ability lock.
* Shared targeting / friendly-fire system with `/godforged trust`.
* Dominion summons with persistent ownership, target filtering mixins and anti-burrow protection.
* Vitalis auto-resurrection (once per 5-minute recharge).
* Admin commands: give, remove, list, inspect, reset, summons remove, reload.
* JSON config, six hand-built 16x16 item textures, G / H keybinds.
* Status: source complete; not yet compiled or play-tested (see README).
