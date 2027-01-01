# GODFORGED

Twelve divine gems, two bosses, a world-wide Divine Registry, gem rituals and the Shogun Blade with devastating, server-authoritative abilities for competitive Fabric SMP servers.
Minecraft Java **1.21.11** · Fabric Loader 0.20.1+ · Fabric API 0.141.4+1.21.11 · Java 21 · Yarn mappings · mod ID `godforged`.

## Verification status (read this first)

| Level | Status |
|---|---|
| Source written for every gem, ability, command, mixin, packet, asset | Yes |
| Static checks (brace balance, import scan) | Passed |
| **Compiled with Gradle / Loom** | **NO - not yet.** The authoring sandbox had no Gradle, javac or network |
| Automated tests | None exist |
| Dedicated-server tested | NO |
| In-game multiplayer tested | NO |

No ability is claimed to work in-game. The first `gradle build` may surface a few compile errors from
1.21.11 Yarn name differences; see "If the build fails" below. The remapped JAR is produced by the build, not shipped here.

## Building the JAR

Option A - GitHub (no local setup): push this folder to a repo. `.github/workflows/build.yml` builds it
and uploads `godforged-jar` (the remapped JAR, `build/libs/godforged-1.4.0.jar`) as a workflow artifact.

Option B - local: install JDK 21 and Gradle 9.2+, then
```
gradle wrapper --gradle-version 9.2.0   # once, generates ./gradlew
./gradlew build
```
Output: `build/libs/godforged-1.4.0.jar` (use this one, not `-sources`). Put it in `mods/` together with Fabric API. Needed on
**both server and clients** (keybinds, item models and cooldown sync are client-side).

Check <https://fabricmc.net/develop> if Gradle can't resolve `yarn_mappings`, `loader_version` or `loom_version`
in `gradle.properties`.

## 3D effects and the Shogun's body

Abilities and boss attacks are built from real 3D models, shown as display entities (nothing is needed on the client beyond this mod, and it works on a dedicated server).
Models: `assets/godforged/models/item/fx`, generated per gem colour by `tools/gen_fx.py`; scripts: `effect/Props3D.java`. The spells have casting circles, eased growth, glowing mote ribbons and burst finales. They are on exactly these abilities:
Azure Void 1 (a rift swallowing shards and sparks) and 2 (homing meteors with star ribbons), Umbra 1 (crossing scythes with crescent after-images) and 2 (whipping thorn tendrils),
Vitalis 1 (a blooming lotus), Chronos 1 (a grand clock with accelerating hands) and 2 (two little hourglasses drifting around you for 4 s), Tempest 1 (storm cloud, orbs, lightning) and 2 (homing lightning spears),
Godforged 2 (greatsword slashes with light motes), Kragon 1 (dragon jaws) and 2 (a mini dragon with an ember ribbon) and Mirage 1 and 2 (shards and a shattering mirror).
Everything else keeps its normal effects. Boss attacks use few particles (`Fx.density`) and 3D props instead.

The Last Shogun's body is your Blockbench model: `tools/convert_shogun.py` turns `crimson-shogun.bbmodel` into `data/godforged/shogun_rig.json` (bones, pivots, animations, plus four I added: guard, exposed, parry, death) and one
item model per bone under `models/item/shogun`; `entity/boss/ShogunRig.java` poses about 60 display entities from the animations every other tick. The server needs the `DisplayEntityInvoker` mixin for this.

**Mirage copies** are real bodies with exactly 20 HP that move at player speed and swing at a player's rhythm: they wear your armour and carry your weapon, share your potion effects, walk, sprint and jump with real physics, hit with your attack strength (critical hits when falling), 
can be hit (not by you or your friends) and can die. They never drop items, and gems / the Shogun Blade are never copied.

## Controls

* **G** - ability 1, **H** - ability 2 (rebindable under Controls > GODFORGED).
* The gem in your main hand, then off hand, then first gem in your inventory decides which abilities fire.
* Passives apply while an owned gem is anywhere in your inventory.
* The client only sends "key N pressed". The server checks ownership, cooldown, packet spam and whether another ability is running.

**Keys:** G / H = your gem. **R / V = the Shogun Blade's two abilities** (blade in the main hand), so a gem in your off hand or inventory keeps working at the same time.
If you carry no gem at all, G / H fall back to the blade.

## Commands

| Command | Permission | Effect |
|---|---|---|
| `/godforged give <gem> <player>` | op 2 | grant ownership + item |
| `/godforged remove <gem> <player>` | op 2 | remove ownership, item, cooldowns (and Dominion summons) |
| `/godforged list` | op 2 | gems, abilities, cooldowns |
| `/godforged inspect <player>` | op 2 | owned gems, cooldowns, trusted count, summons |
| `/godforged reset <player>` | op 2 | clear cooldowns, cancel active abilities, remove summons |
| `/godforged summons remove <player>` | op 2 | remove Dominion summons |
| `/godforged reload` | op 2 | reload `config/godforged.json` |
| `/godforged boss summon forgemaster`, `despawn`, `status`, `reset` | op 2 | see "The First Forgemaster" below |
| `/godforged registry`, `/godforged release <gem>` | op 2 | list who owns each gem (with serial status) / free a gem's slot |
| `/godforged core give <player>` | op 2 | give a Forgemaster's Core |
| `/godforged ritual status`, `ritual start <gem> [seconds]`, `ritual cancel` | op 2 | inspect, test-start or cancel a Divine Ritual |
| `/godforged boss summon shogun`, `boss despawn shogun` | op 2 | summon or dismiss The Last Shogun |
| `/godforged item blade\|oath <player>` | op 2 | give the Shogun Blade or Shogun's Oath |
| `/godforged trust add\|remove\|list [player]` | everyone | your protected allies (friendly-fire immunity + summon/meteor exclusion) |

Gem ids: `godforged`, `crimson`, `azure_void`, `vitalis`, `dominion`, `cataclysm`, `tempest`, `chronos`, `umbra`, `glacies`, `mirage`, `kragon`.
Gems have no crafting recipe. They come from admins, the Forgemaster's Core (pick one) or a Divine Ritual, and are governed by the Divine Registry below.

## Gems

| Gem | Passive | G | H |
|---|---|---|---|
| GODFORGED | Strength II, Speed II, Resistance II; fire / wither / fall immunity | **Divine Ascension** (60 s): 7 s camera-directed **elytra-style flight** with golden feathered wings, 30 b/s, carves blocks ahead (never block entities/bedrock), unhittable. Captures up to 12 entities (14 dmg), **dragged targets take 6 dmg every second** until it ends, released with knockback (10 dmg) | **Heaven's Punishment** (35 s): lifts up to 5 enemies, 6 punches of **15 dmg** (+ stun + knockback), returns them over their origin ~5 blocks up, final slam (20 dmg) |
| CRIMSON | Strength II, Resistance II | **Crimson Pursuit** (45 s, 7 s long, **elytra flight + flame wings, smoothed ease-in/ease-out motion, wind-up lunge, sword-draw slash arcs**): fly up -> auto-track a nearby entity -> rush down with a firework whoosh -> strike and launch it -> fly up as it flies -> repeat. Hit damage ramps **20 -> 25 -> 30 and stays 30**. Every dive after the first has a 30 % chance to be dodged | **Crimson Cataclysm** (55 s): charge, dive, 9-block shockwave (20-34 dmg), burning, strong knockback |
| AZURE VOID | Speed III only | **Event Horizon** (50 s): rift pulls enemies for 4 s, blindness + brief stun, 22 dmg collapse, outward launch | **Celestial Annihilation** (80 s): up to 8 homing meteors (max 3 per target, 40 block search), 6-block blast, 4.5-block crater, 34 dmg |
| VITALIS | **Health Boost III is permanent** while carried; Regeneration II pulses every 7 s; **Absorption II is replenished every 15 s** | **Genesis Pulse** (40 s): heal 12, cleanse debuffs, Resistance II for you + trusted allies, 14 dmg to nearby undead | **Last Bastion** (90 s, 8 s): Resistance II, Absorption III, heal 50 % of damage taken, heal 10 + Regen at end. **Auto-resurrection** once per 5 min, 5 s invulnerable |
| DOMINION | Strength I, Resistance I | **Piglin Legion** (60 s): up to 5 persistent Diamond-Axe Piglin Brutes, Speed II. They **actively defend you**: they attack whoever hurt you, whoever you fight, and nearby hostiles | **Warden** (150 s): one persistent Warden, **nerfed: 300 HP (vanilla 500), 18 melee dmg (30), slower**, no burrowing |
| CATACLYSM | Strength II, Resistance I | **Orbital Strike Cannon** (**60 s**, rod-snap sound; **each TNT blows exactly 0.5 s after it touches the ground**): **4 exact circular rings** (20 @ r17, 16 @ r13, 12 @ r9, 8 @ r5) + 1 centre = 57 TNT. **All 57 start stacked in the centre; as they fall they fan out into the four circular rings**, each landing on its slot and blowing 0.5 s after touching the ground, ~35 dmg each (vanilla TNT ~29) | **Stab Shot** (**90 s**, rod-snap sound): 96-block ray, shorter wind-up, explosion **70 dmg at the centre (45 at the edge)**, deep shaft, knockback after the crater exists |
| TEMPEST | 20 % chance for every **critical hit** to call armour-piercing lightning | **Thunderclap** (45 s): for **10 s** every entity near you is struck by armour-piercing cyan lightning, two bolts at a time | **Heaven's Wrath** (90 s): marks up to 8 enemies, then **5 heavy-knockback armour-piercing strikes**; every strike refreshes **15 s of Slowness II, Weakness and Mining Fatigue** |
| CHRONOS | **Resistance II** permanently while carried | **Temporal Prison** (40 s): for 8 s enemies in a 7-block area get **1 of every 3 of their ticks**, so everything they do is slower (movement, eating, regeneration, cooldowns). Players also get a light slow, because a player's own movement is simulated by their client | **Rewind** (25 s): returns you to where you stood ~4 seconds ago (same dimension) and restores 60 % of the health lost in the last few seconds |
| UMBRA | Permanent **Night Vision** and Strength I (**Strength II in the dark**, light level 7 or lower) | **Shadow Step** (35 s): blink up to 18 blocks along your line of sight, stopping before any wall, and cut down everything you pass through (22 armour-piercing damage, Blindness, Weakness). Brief invulnerability, no fall damage, a smoke afterimage lingers | **Eclipse** (90 s): 8 s of night in a 12-block dome that follows you. Enemies inside are blinded, darkened, slowed and drained; you turn invisible, fast and strong. The dark then collapses inward, dragging everything to the centre for 20 more damage |
| GLACIES | **Resistance I**, immune to freezing and powder snow; **anything that hits you is chilled** (slowed and frosted) | **Absolute Zero** (55 s): short charge, then a 12-block frost nova: 16 damage, deep freeze, Slowness IV, and every enemy (up to 8) **sealed in a shell of packed ice for 5 s** (placed only into free air, melts afterwards) | **Blizzard** (100 s): 10 s of storm that follows you (14 blocks): slows and creeps-freezes everything inside, frostbite damage, and an **ice spear falls on a random enemy every 1.5 s** (10 damage, knock-up). You get Speed II and Absorption |
| MIRAGE | **20 % chance to evade any attack completely** | **Phantom Dominion** (45 s): 4 copies of you (your skin, armour and held item, never a gem) walk your own path at different angles and strike enemies within 3 blocks; only you are real, a copy dissolves when hit | **Reality Break** (90 s): every enemy within 14 blocks is stunned 3 s, blinded and nauseous, gets every harmful effect for 8 s, has its inventory scrambled and cannot damage anyone for 8 s |
| KRAGON | Freeze buildup melts away, freeze damage cut to a third, Speed on snow and ice | **Karnage** (50 s): mark an area; enemies are stunned for 3 s while three waves of dragon fangs bite and wear down their armour | **World's End** (130 s): dragon pillars erupt under enemies (heavy damage and launch), leave a permanent crater, stand about 13 s and a dragon head on top burns nearby enemies |

Cooldowns the brief did not specify (Azure Void both, Vitalis G, Dominion G) are my choices; Cataclysm was shortened (90 s -> 60 s, 140 s -> 90 s) and the Warden lengthened (120 s -> 150 s). Edit them in `gem/*Gem.java`.

## Divine Registry

One legitimate item exists per gem in the whole world (`godforged_registry.json` in the world folder, written atomically). Every gem item carries a serial number.
Only the registry's current serial works; copies, stale items and duplicates are destroyed. A gem is *Available*, *Reserved* (a ritual is making it) or *Claimed*.
Right-click a gem to attune it to yourself; that is also how you take one from a dead player. **Gems always drop on death, even with `keepInventory`**, and are never re-issued.
If the legitimate item is destroyed (void, lava, despawn) its slot is freed and the old serial is revoked. Gems resist explosions. Old saves migrate once on join.
The Forgemaster's Core is one physical item per encounter: right-click to pick one gem; claimed gems are shown locked.

## Divine Rituals

Every gem has one recipe, shown in game with `/godforged recipe [gem]`:

| Gem | Ritual ingredients (all consumed) |
|---|---|
| GODFORGED | 1x Nether Star, 8x Gold Block, 2x Diamond Block, 1x Totem Of Undying |
| CRIMSON | 1x Wither Skeleton Skull, 16x Blaze Rod, 1x Netherite Ingot, 8x Crying Obsidian |
| AZURE VOID | 12x Ender Eye, 2x Dragon Breath, 4x Echo Shard, 8x Crying Obsidian |
| VITALIS | 1x Totem Of Undying, 8x Golden Apple, 4x Emerald Block, 1x Heart Of The Sea |
| DOMINION | 2x Netherite Ingot, 8x Emerald Block, 4x Diamond Block, 8x Netherite Scrap |
| CATACLYSM | 64x Tnt, 16x Fire Charge, 2x Netherite Ingot, 16x Obsidian |
| TEMPEST | 8x Lightning Rod, 1x Heart Of The Sea, 16x Prismarine Crystals, 8x Amethyst Block |
| CHRONOS | 8x Clock, 4x Echo Shard, 8x Gold Block, 16x Ender Pearl |
| UMBRA | 1x Wither Skeleton Skull, 2x Sculk Catalyst, 16x Ink Sac, 8x Phantom Membrane |
| GLACIES | 32x Blue Ice, 32x Packed Ice, 4x Echo Shard, 16x Sculk |
| MIRAGE | 8x Ender Eye, 16x Phantom Membrane, 4x Dragon Breath, 32x Amethyst Shard, 1x Spyglass |
| KRAGON | 6x Dragon Breath, 2x Netherite Ingot, 32x Magma Block, 16x Blaze Rod |


Build the altar (3x3 gold blocks under a **Ritual Core** block, a ring of 16 chiseled quartz around it, four quartz pillars topped with sea lanterns), right-click the core and
choose a gem whose slot is free. The gem's own ingredients are consumed. The ritual takes 10 minutes. Every two minutes **all online players** get a broadcast with the dimension and
X/Y/Z, guardians spawn, and if the core is removed the ritual pauses. At the end the gem manifests and the first player within 2.5 blocks claims it. Ritual Core recipe: gold block, obsidian, nether star.

## The Last Shogun

`/godforged boss summon shogun` (open world, no arena). Three phases; a telegraphed combo, a dash along a red path, slash lanes, blade rain on marked ground and, in phase 3,
shadow clones that cut in one after another. His **guard stance** parries melee from the front (and punishes you) and sends projectiles back; if nobody falls for it the guard breaks and he is exposed.
He drops **Shogun's Oath**; right-click it for the **Shogun Blade** (netherite-axe damage, netherite-sword attack speed, unbreakable). Blade: **Drawing Cut** (G), **Crimson Tempest** (H), **Bloodthirst**
passive (heal 15 % of damage dealt) and it knocks a blocking player's shield out of use for 5 s. The blade is not unique.

## Config (`config/godforged.json`)

`ritualAbandonMinutes`, `mirageCloneCount`, `mirageCloneSeconds`, `mirageCloneDamage`, `mirageEvadeChance`, `mirageBreakSeconds`, `kragonArmorDamageShare`, `shogunHealth`, `shogunDamage`, `shogunOathPerPlayer`, `maxPiglins`, `ascensionBreaksBlocks`, `cratersBreakBlocks`, `blockBreakCapPerAction`, `blockBreakCapPerTick`, `damageScale`.


## The First Forgemaster (endgame boss)

A three-phase fight inside a temporary floating arena, **The Origin Forge**. Summoned only by an administrator:

| Command (op 2) | Effect |
|---|---|
| `/godforged boss summon forgemaster` | builds the arena `bossArenaAltitude` blocks above you and carries you and players within 20 blocks up to it |
| `/godforged boss status` | stage, boss HP/phase/state, player count, build progress |
| `/godforged boss despawn` | dismisses the boss, returns players, removes the arena |
| `/godforged boss reset` | same as despawn; with no fight running it also sweeps an arena left by a crash |

* **Phase I - The Bound Creator (100-70 %)**: Forge Strike, Forge Pulse (expanding ring, jump it), Prismatic Orbs (homing, one colour per gem), Gravity Seal (marked floaty/slow zones), Ancient Protection (6 s damage reduction, long cooldown).
* **Phase II - The Shattered God (70-30 %)**: the armour breaks away and floats as fragments. Adds Reality Fracture, Gem Echoes (six original boss abilities: fire, gravity well, self-heal, vex minions, falling blasts, divine beam), Celestial Collapse (pull, then a jumpable wave) and Unstable Core (exposed core takes 1.6x damage).
* **Phase III - The Original Source (30-0 %)**: Sixfold Cataclysm (six sequenced zones, one per gem), World Reforging (temporary walls in two sectors), Primordial Judgment (marks, four rounds of bursts) and a one-time **Final Revelation** below 15 %: take cover beside a pillar or take 60 damage, after which the boss is exhausted (2x damage for 8 s).
* Transitions at 70 % and 30 % are invulnerable, animated, announced with sound, and reshape the arena floor. Every attack has a ground, beam or ring telegraph that matches its hitbox. A single hit is capped at 6 % of max health.
* **Multiplayer**: one encounter per server (no duplicate summons); health +50 % and damage +25 % per extra player (max 6 counted); weighted attack choice with cooldowns and a penalty for repeating the last attack; the target is re-rolled every 6-12 s; damage is credited per player (a Dominion summon credits its owner).
* **Rewards**: the boss drops exactly one thing: the **Forgemaster's Core**, given once to each player who dealt at least 2 % of its health. **Right-click the core** to open a menu showing every gem with its two abilities, then click the one you want: one core is spent and that gem is yours (a gem you already own is refused without spending the core). There are no recipes any more.
* **Unbreakable arena**: while the encounter lasts nobody can break the Origin Forge's own blocks (floor, pillars, temporary walls), even in creative, and the Cataclysm gem's terrain damage skips them too. Anything that removes one anyway (explosions, pistons, fluids, other mods) is put back within half a second. **Players can still build in the arena**: blocks they place are not protected, so they can place and remove their own blocks freely. When the fight ends the arena is removed; player-built blocks are left alone.
* **Safety**: the arena is only placed into air and records every block it places; cleanup removes only blocks that are still exactly what it placed. A `godforged_arena.json` in the world folder remembers arenas and return positions, so a crash, a restart or logging out mid-fight never strands anyone in the sky or leaves the platform behind. Players who fall are rescued and returned to where they stood.
* **Config** (`config/godforged.json`): `bossEnabled`, `bossHealth` (1200), `bossDamage` (12), `bossArmor` (15), `bossProtectionLevel` (4), `bossMoveSpeed`, `bossKnockbackResistance`, `bossPlayerScaling`, `bossArenaRadius`, `bossArenaAltitude`, `bossRewardMinDamageShare`.
* **Invisible armour**: the boss "wears" a full iron set (15 armour points, applied through the ARMOR attribute) with **Protection IV on all four pieces** (16 protection points = 64 % less damage from sources that do not bypass enchantments). Nothing is equipped or drawn and it can never break. Together with Ancient Protection and the exposed-core windows this makes the boss very tanky: tune `bossArmor`, `bossProtectionLevel` or `bossHealth` in the config if you want it faster.
* **Model (about 200 parts)**: segmented body (chest, abdomen, pelvis, plates, gorget, belt, rune plates, a caged two-part core, cape, tassets, energy tail), a detailed head (skull, jaw, brow, helm, faceplate, crest, horns, five-spike crown), fully articulated arms (shoulder, pauldron with spike, elbow, forearm, vambrace, hand with thumb and three fingers), a halo with four rays, three runed rings, six crystal clusters, shards, armour plates and six wing blades. Phase 1 wears all armour, phase 2 keeps broken pieces and shows floating fragments, phase 3 is the bare radiant form with wings. Every attack has its own pose (wind-up and chop, spread palms, pointing arm, crossed guard, clawed hands, conducting arms, hammering fists, flared wings), and awakening, transitions and death assemble or tear the figure apart.
* **Detailed attacks**: rotating rune sigils and stars under every telegraph, fissures racing across the floor, claw marks from the strike, prism beams to each orb, accretion discs and inflow spirals, scorched beam lanes with travelling rings, falling streaks for the cataclysm echoes, walls that rise layer by layer, targeting beams for Judgment, pillars that feed the Sixfold zones and the finale.
* **Honest limits**: the model is procedural (rings, halo, orbiting crystals and fragments, three phase textures) but has no emissive layer, so the glow comes from particles and bright texture colours. Sounds are layered vanilla sounds; no new audio files are shipped. Nothing about the fight has been playtested.

## Visual & audio system

* **One packet per effect.** The server sends a compact effect packet (ring, wave, helix, implosion, slash, debris, aura, ...) to players within `vfxRange`; each **client** expands it into particles using its **own** quality setting and a hard per-tick particle budget. No server entities or per-particle packets.
* Each gem has its own particle palette; every activation plays an energy-implosion + flash + ground ring, swings the arm (gem "use" animation) and layers a resonance sound. A subtle aura orbits a player holding a gem, and a chime plays when a carried gem's ability comes off cooldown.
* Big hits add expanding shockwaves, block debris, cosmetic (harmless) lightning, burning and a short **camera shake / FOV punch** whose strength falls off with distance. Camera effects never change your real aim or take control.
* Elytra flight pose for **Divine Ascension** and **Crimson Pursuit** (a visual-only pose applied on the clients; the server never sets the real gliding flag, see 1.1.1 in the changelog) with feathered wings of particles.

Client settings (saved to `config/godforged-client.json`):

| Command | Effect |
|---|---|
| `/gfx quality low\|medium\|high` | particle amount (35 % / 70 % / 100 %) and per-tick budget |
| `/gfx camera on\|off` | screen shake + FOV effects |
| `/gfx shake <0-2>` | shake strength |
| `/gfx aura on\|off` | idle gem aura |
| `/gfx status` | show current settings |

Server config additions: `vfxRange` (default 80), `cameraEffects` (server-wide switch), `orbitalBlockCap`.

## Design notes and deliberate deviations

* **Cataclysm TNT** are real `TntEntity` rings, but when they land they are replaced by a controlled blast, not vanilla TNT. That lets the owner and allies be protected and block entities / bedrock be preserved.
* **Meteors / Event Horizon / Pursuit** are server-side tasks with particles, not custom entities.
* **Ascension** sets the player's server-side `allowFlying` flag for 7 s (never synced to the client) so vanilla does not kick for "flying". If your server still kicks, set `allow-flight=true`.
* **Dominion AI**: Piglin Brutes and Wardens are brain-driven. Protection is layered: mixins veto protected targets at the source, a 5-tick controller strips/reassigns targets and keeps Wardens from digging (`DIG_COOLDOWN`), and the damage filter makes harm impossible regardless. Ownership is a persistent entity tag, so it survives restarts.
* **Persistence**: owned gems, cooldowns (absolute game time), trusted allies and the resurrection timer use a Fabric data attachment (copied on death).
* **Cleanup**: tasks are cancelled on death, disconnect, dimension change and server stop (gravity restored, held targets freed, stray TNT removed).
* Summoned mobs may still drop their diamond axe on death.
* **Dominion fix (1.2.0)**: the real bug was that a Piglin Brute's fight task forgets any attack target that the vanilla brute logic does not itself return, so brutes ignored the targets they were given. They are now driven through the memory that logic reads first (`ANGRY_AT`), always prioritise whoever attacked the owner, and a new `MobEntityMixin` stops the despawn / Peaceful check from deleting them.
* **Dominion spawn hardening (1.1.1)**: I could not reproduce the missing brutes without a running game, so I hardened every likely cause: free-space search around the owner (several radii/heights), spawn verification with a warning in the server log if the world refuses the mob, a mixin so Dominion summons are not deleted on Peaceful difficulty, and an action-bar message that says how many spawned. If it still fails, the log line starting `Dominion:` says why.
* **Orbital Strike**: damage stacks from every TNT in range, so a target in the middle will almost certainly die. Block removal uses a cheaper no-neighbour-update mode and the `orbitalBlockCap` limit to avoid a lag spike.
* **Elytra pose** is sent as a small S2C packet (`GlidePayload`) and applied client-side by `ClientGlide`. It follows the player's own look direction and expires by itself after 1.5 s if the "off" packet is lost.
* **No Glowing effect** is applied by any ability. Summons saved by 1.1.0 lose their old infinite Glowing automatically.
* Mixins `CameraMixin`/`GameRendererMixin` (client) use `require = 0`: if a target is renamed the shake/FOV simply does not apply.

## If the build fails

All version-sensitive calls are isolated in `util/Compat.java`, so most fixes are one line:

* `getEntityWorld()` -> `getWorld()` (older Yarn) in `Compat.world`
* `hasPermissionLevel(2)` -> the 1.21.11 permission check in `Compat.isAdmin`
* `requestTeleport`, `velocityModified`, `timeUntilRegen`, `fallDistance`, `Brain.getOptionalRegisteredMemory`
* `KeyBinding.Category.create(...)` in `client/GodForgedClient`, `addParticleClient` in `client/ClientCompat`, `startGliding/stopGliding` in `ClientCompat.setGliding`
* Mixins use `require = 0`, so a renamed target skips that mixin instead of crashing (the tick controller + damage filter still protect owners).

Send me the Gradle error output and I'll patch it.
