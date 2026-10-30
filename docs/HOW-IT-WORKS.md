# How it works

The technical notes: what each half does, how the two games talk, how to build both halves and the test
tools. Players want the [README](../README.md) instead.

You play in a normal Minecraft world as V1. ULTRAKILL runs hidden next to Minecraft and supplies the
movement, weapons, arms and HUD. Minecraft supplies the world, the blocks and the mobs. It was built in six
stages and then in numbered rounds of fixes and features; "round 25" and the like below say which round
added something.

- **Stage 1:** the two games find each other on 127.0.0.1, show the link status, and exchange pings and
  messages.
- **Stage 2:** once Minecraft has a world open, ULTRAKILL loads an emptied Sandbox. The blocks around you
  become solid ULTRAKILL ground, and V1 drops onto the spot where Steve stands.
- **Stage 3:** you play in Minecraft's window. Your keys and mouse drive V1 with ULTRAKILL's movement.
  Minecraft renders from V1's camera, and Steve's body stays on V1's feet. F7 switches between V1 and plain
  Steve.
- **Stage 4:** V1's arms and weapons, shots, effects and ULTRAKILL's HUD and crosshair are drawn into
  Minecraft's picture. Whatever is behind a Minecraft block stays hidden. Minecraft's own hotbar, hearts
  and crosshair are hidden while you're V1.
- **Stage 5:** every ULTRAKILL weapon, punch and explosion hurts Minecraft's mobs, with blood, headshots,
  style points, and Minecraft's own drops, experience and advancements. Coins ricochet into mobs,
  explosions and heavy hits knock them flying, and blood stains Minecraft's blocks (and stays behind mobs
  standing in front of it). The Firestarter's gasoline coats mobs (they look oiled) and pools on the ground, and
  fire sets mobs alight in both games; a mob already burning in Minecraft lights the gasoline it walks into.
  Burning gasoline sets wood, leaves, wool and plants alight, and Minecraft's fire and lava light gasoline. The
  Whiplash pulls small mobs in and pulls V1 to big ones. Damage to the player hurts V1 instead of Steve. The Feedbacker parries
  every Minecraft projectile (arrows, fireballs, snowballs, potions, shulker bullets, llama spit, wind charges, ender
  pearls): they fly back where you aim (the Jackhammer's strike knocks them back too), and you get ULTRAKILL's parry (full health, "PARRY"). Your own arrow, punched right
  after you shoot it from a bow or crossbow, gets ULTRAKILL's projectile boost (the blue arm punches, the arrow goes twice as
  fast, scores "+ PROJECTILE BOOST" and explodes where it hits, as ULTRAKILL's boosted projectiles do), and an ender pearl you threw can be punched somewhere else on its way and takes you where it lands. V1's arms and gun are lit by Minecraft's light where you stand (dark at night and in caves),
  and blood takes the light of the block it lies on. When V1 dies, R (or a click) brings it back where Minecraft
  would respawn you: your bed or respawn anchor, or the world spawn.
- **Water, lava and portals:** Minecraft's water is ULTRAKILL water for V1: it sinks slowly, floats, splashes,
  hears the muffled underwater sound, and skims across the surface when it slides onto it. Lava moves V1 the same
  way, and burns it by Minecraft's rules (water puts the fire out). Nether portals, end portals and end gateways
  take V1 through, and so do `/tp` and anything else that moves the player: V1 goes where Steve was put.
  Pressure plates, tripwires, cactus, fire and magma notice V1 too.
- **Third person:** Minecraft's perspective key (F5, or whatever it's bound to) shows V1 over its right shoulder or
  from the front: ULTRAKILL draws its picture from there, with V1's own animated body (running, jumping, sliding,
  aiming, holding its weapon) instead of the first-person arms and guns. The camera is held steady to V1's head (no
  walking bob; steps up are smoothed for V1's body too), and the crosshair moves slightly to show where shots land.
  V1's body is lit by Minecraft's light like the arms are, apart from its glowing wings. How far back, right, up and
  in front the camera sits is in the settings menu (below).
- **Stage 6:** ULTRAKILL's explosions (rockets, cores, cannonballs, the overpumped shotgun and so on) break
  Minecraft's blocks as TNT would: dirt and wood easily, stone a little, obsidian and bedrock never, some of them
  dropping as items, TNT in the blast lit. The hole is solid ground for V1 again within about a tenth of a second, so
  V1 can walk straight into it. Minecraft's own explosions (creepers, TNT) hurt V1 and push it. How hard ULTRAKILL's
  explosions hit is in the settings menu (below), and Minecraft's TNT game rules apply.
- **Minecraft's rules on V1:** the blocks V1 is on and in work on it as on Steve: ice is slippery, soul sand and honey
  are slow (honey jumps are low and its sides slow a fall), slime and beds bounce a fall back, cobwebs, berry bushes and
  powder snow hold V1 back, ladders, vines and scaffolding are climbed (walk into them, or hold jump), bubble columns
  lift and drag. The player's effects work on V1: Speed, Slowness, Jump Boost, Levitation, Slow Falling,
  Regeneration and Instant Health (V1 heals), Poison (never kills), Strength and Weakness (V1's damage to mobs),
  Resistance. Steve's armor and its enchantments protect V1, golden apples' absorption hearts too, mobs' hits knock V1
  back, and a totem of undying in Steve's hand saves V1 from a death.
- **Fists on blocks:** a Feedbacker punch (the blue arm) on a block uses it as an empty-handed right click (doors,
  trapdoors, gates, buttons, levers, chests, crafting tables, beds), and on a villager, a pet of yours or an allay uses
  them instead of hitting them. Knuckleblaster punches (the red arm) dig at a block as Steve's bare hand would, and break
  it once it's done (dirt in one punch, wood in three; stone needs a tool). The Jackhammer (the shotgun's alternate) mines:
  one strike at a block within 4 blocks breaks anything an iron pickaxe can mine, with an iron pickaxe's drops (stone gives
  cobblestone, diamond ore a diamond); obsidian, ancient debris and bedrock stay (the pickaxe is a Balance setting, round 30).
- **The inventory and V1's blue hand:** Tab opens Minecraft's inventory while you're V1 (and closes it). Click an item and
  the inventory closes with that item in V1's blue hand; hold the button and drag an item to move it to another slot.
  A block is held the way ULTRAKILL holds a skull; anything else (a sword, a pickaxe, a bucket, food) shows on the left of
  the screen like Minecraft's offhand item, with the blue arm out of the way. The Feedbacker's punch key then uses it
  as Steve would: blocks are placed, swords and axes hit, pickaxes and shovels mine while the key is held, food is eaten,
  buckets fill and pour, bows draw. A Knuckleblaster punch (or ULTRAKILL's change-arm key) empties the hand again, and
  so does using up the stack. The item really is in Steve's hand (his selected hotbar slot; one from the rows above
  moves down into the hotbar, as Minecraft's pick-block does), so Minecraft's own rules apply: stacks run down, tools
  wear, swords have their cooldown. In creative, an item clicked in a creative tab comes as a full stack.
  Pressing F with something in V1's hand as a mob winds up a hit (its yellow flash) parries it, as a Feedbacker punch does.
- **The Sandbox arm and ULTRAKILL's own enemies:** the Sandbox arm (6) works here: its spawn menu takes Minecraft's mouse
  cursor, Destroy breaks Minecraft's blocks and removes mobs, Move carries and throws mobs, and the enemies it spawns walk on
  Minecraft's ground. They come at 80% of ULTRAKILL's size, so a Filth is about a zombie's height (at their own size,
  ULTRAKILL's husks stood taller than V1 and Minecraft's mobs). They fight Minecraft's mobs, every kind, both ways. Whom
  they go for depends on your game mode: in survival they go for V1, switch to a mob that hurts them, and back to V1 when V1
  hurts them or the mob is gone (whoever hit them last); in creative they go for the nearest mob they see, wait when there's
  none, and leave V1 alone even when V1 hits them. Hostile mobs go for whichever is nearer, V1 or one of them, iron golems
  attack them like any monster, and a mob one of them hurts fights back (or flees).
  Hits count on V1's scale both ways (a Filth's swipe takes half a zombie's health, two zombie hits kill a Filth). A mob
  launched by a ground slam or a rocket is seen going up the moment ULTRAKILL launches it. They walk up and down steps of one
  block (not two), fall as soon as the blocks under them are broken, and are lifted out if a block ends up where they stand.

- **The settings menu (round 25):** Minecraft's pause menu has a button **ULTRAKILL x Minecraft Settings**. In it:
  - **Open ULTRAKILL Settings...** opens ULTRAKILL's own options over the game, with Minecraft's mouse (only while you're V1);
    Minecraft's world pauses meanwhile, and Esc closes them.
  - **Potato Mode** and **Super Potato Mode**: lighter graphics in both games. Minecraft's own options are lowered (view distance,
    clouds, particles, shadows; super also smooth lighting, leaves, biome blend) and come back as they were when it's off (one you
    changed meanwhile stays yours); ULTRAKILL's are only read lower while the mod runs (less gore; super also simple explosions,
    fire and spawn effects, no hit sparks, half the blood stains, the picture at most 540 tall), never written to its files.
  - **Blood Stains** on or off (off also clears them, and saves Minecraft the work of keeping them behind mobs).
  - **Give All Weapons**: every ULTRAKILL weapon and arm here, whatever the save has; the save is never changed.
  - **Remove All Weapons**: no guns and no Sandbox arm (V1 keeps its fists and the Whiplash); turning it on turns Give All Weapons
    off and the other way round; the save is never changed.
  - **Progression Mode** (round 28): start from nothing in this world: no guns, no Sandbox arm and 0 P (only in this mod; each world keeps its own
    progress, in `ukpassthrough_progression.json` in its folder). Experience you pick up turns into P instead (200 P a point: a
    zombie's experience is 1,000 P), shown above the hotbar, and you buy weapons with it at the terminal (Change Loadout...).
    ULTRAKILL's own prices for its variants (7,500 to 100,000 P); the base guns it never sells cost 2,500 (Piercer) to 50,000 P
    (Electric). Owning a weapon's three variants unlocks its alternate. The arms stay. Only one of Give All Weapons, Remove All
    Weapons and Progression Mode is on at a time; turning it off gives your normal weapons back, and turning it on again in that
    world carries on where it was.
  - **Change Loadout...** (round 27b): ULTRAKILL's own shop terminal screen (SmileOS, from the Sandbox's STORE) opens as a menu over the
    game, and you click it with your mouse (weapons, their variants equipped, unequipped or alternate, their order, the arms, colours
    and the rest of its pages). Esc closes it. What you equip there is the mod's
    own loadout (your ULTRAKILL loadout isn't changed), and nothing can be bought (a weapon your save doesn't have says
    "Unavailable"; Give All Weapons gives them all). Greyed while Remove All Weapons is on. **Use My ULTRAKILL Loadout** goes back to
    yours.
  - ULTRAKILL's **volume, mouse sensitivity, field of view and screen shake** (its real settings).
  - **Block breaking**: how strong explosions are on blocks, slams breaking blocks, glass shattering.
  - **Enemies and fights**: ULTRAKILL's enemies' size, whether they fight Minecraft's mobs, V1's damage to mobs, the damage V1 takes.
  - **Camera and screen**: the third-person camera's distance, side, height and front distance, the connection line, Minecraft's
    light on V1 and the enemies.
  - **Controls Guide...** lists what every key does while you're V1 (ULTRAKILL's keys as you've bound them there).
  - **Balance...** (round 30): a page of sliders, each at the mod's usual value to begin with. P and prices: P per point of
    experience (200), Progression Mode's gun prices (100%). Explosions on blocks, for each kind (rockets, cannonballs, Core Eject,
    the overpumped Pump Charge, the Jackhammer's blast, the Knuckleblaster's blast at 25%, the Malicious beam, ULTRAKILL's enemies,
    other explosions): its size on blocks, and the toughest blocks it breaks (Like TNT, the usual; or Nothing, Soft Blocks, Stone,
    Iron Ore, Diamond Ore, Obsidian, by the pickaxe a block needs, every block up to that breaking as easily as dirt; bedrock never).
    Slams and mining: the height of a slam that breaks soft blocks at once (20 blocks), the slam's size, how much a Knuckleblaster
    punch digs, which pickaxe the Jackhammer mines as (Iron; Off: it doesn't mine). Damage and mobs: parry damage, knockback on mobs,
    a mob attack's windup (0.30 s), a mob's reach on V1 (50% of Steve's), ULTRAKILL's enemies' damage to mobs and mobs' damage to
    them. Its own **Reset to Default** puts only these back to the usual values.
  - **Safe Building** (round 30, on by default): blocks you place, in any game mode, can't be broken by ULTRAKILL's explosions (its
    enemies' too), slams, glass shattering or fire that burning gasoline started (it neither burns them nor spreads over them); paintings,
    item frames and armor stands are kept from those explosions too. Punches and the Jackhammer still mine them, TNT still goes off,
    and Minecraft's own creepers, TNT and fire are as ever. The placed blocks are remembered per world in `ukpassthrough_placed.dat` in
    its folder; blocks placed before round 30 aren't known.
  - **Reset to Default** puts everything back as it was when the game started (ULTRAKILL's settings as when it started).
  The settings are kept in `config\ukpassthrough.json` in Minecraft's game folder (with Minecraft's options from before potato mode).
- **ULTRAKILL's assist options (round 25b)** work here: damage taken, infinite stamina, no hard damage and the rest act on V1 as in
  ULTRAKILL; game speed slows Minecraft's world too while you're V1 (its tick rate), and auto-aim aims at Minecraft's mobs.

## Developer setup

How a player installs and starts the mod is in the [README](../README.md). The development PC used:

- a Minecraft Launcher installation with Fabric Loader for 26.3 and its own game folder (`game\minecraft` in
  this project, which git ignores), holding the built mod and Fabric API in `mods\`
  (`tools\setup_minecraft.py --loader <version> --mods <jars>` makes one);
- an r2modman profile for ULTRAKILL called "UK Passthrough" with only BepInEx (BepInExPack 5.4.2100) and this
  plugin, in `%APPDATA%\r2modmanPlus-local\ULTRAKILL\profiles\UK Passthrough\`;
- `tools\start-ultrakill.bat`, which starts ULTRAKILL through Steam with that profile's BepInEx. Like r2modman's Start modded, it
  first copies the profile's doorstop (`winhttp.dll`, `doorstop_config.ini`) into ULTRAKILL's folder when another profile's is there
  (a profile with BepInEx 5.4.23 leaves Doorstop 4, which can't start this profile's BepInEx 5.4.21).

The two games can start in either order. The ULTRAKILL plugin keeps trying to connect every second.

### Commands and keys

| where | what | does |
|---|---|---|
| Minecraft | R (V1 dead) | restarts V1 at the last spot where it stood on the ground (a left click works too) |
| Minecraft | F5 (or whatever Minecraft's "Toggle Perspective" is bound to) | first person, third person behind V1, third person in front of V1 |
| Minecraft | F7 | V1 mode on/off. On (the default): ULTRAKILL gets every key and mouse button except Esc, T, /, Tab and F1-F12, which stay Minecraft's. Off: you're Steve, V1 waits, and it comes back at Steve's spot when you press F7 again. |
| Minecraft | Tab (V1 mode) | opens and closes the inventory: a click puts an item in V1's blue hand, a held drag moves it. ULTRAKILL's own Tab (its stats) isn't reachable while V1 plays. |
| ULTRAKILL | its Feedbacker punch key (F by default), while V1 holds something | uses what V1 holds, as Minecraft's right click (blocks, food, buckets) or left click (swords, axes, pickaxes, shovels, spears, the mace); held down, it keeps going |
| ULTRAKILL | its Knuckleblaster punch key (G by default) or change-arm key | empties V1's blue hand (and punches, as usual) |
| Minecraft | `/uk` | says whether ULTRAKILL is connected, how many block sections it has, and where V1 is |
| Minecraft | `/uk ping` | measures the round trip to ULTRAKILL |
| Minecraft | `/uk say <text>` | shows the text in ULTRAKILL's corner |
| ULTRAKILL | F8 | sends a hello that shows up in Minecraft's chat |
| Minecraft | Esc → **ULTRAKILL x Minecraft Settings** | the mod's settings menu (below) |
| ULTRAKILL | F9 | shows or hides the grey blocks while V1 mode is off (they stay solid either way, and are always hidden while V1 plays) |

## How it fits together

```
Minecraft 26.3 + Fabric (mc/)                         ULTRAKILL + BepInEx 5 (uk/)
  UkLink: WebSocket server 127.0.0.1:25600  <====>      Link + WebSocketClient: connects, reconnects
  BlockStream: sections around V1  ----- binary ---->     SectionData (parsed on the link thread)
    SectionEncoder: collision shapes per block            BlockWorld + Mesher: one MeshCollider per section
      and water and lava                                  Liquids: water and lava as ULTRAKILL Water
    ClientLevelMixin: block changes -> resend             Arena: loads + empties the Sandbox, places V1
  InputForwarder: keys and mouse  ------- in ------->     InputFeeder: virtual keyboard and mouse
  V1State, CameraMixin, PlayerFollow  <---- cam -----     V1's camera, feet and velocity, every frame
  FrameOverlay  <-- shared memory "Local\UKPassthroughFrame" --  Layering + SharedFrame: ULTRAKILL's picture
  MobStream: living things nearby  --- mobs ----->      Mobs: an invisible enemy stand-in per mob
  MobHits: hurts the real mob  <------- hit -------     Patches: DeliverDamage on a stand-in
                               -------- hitres --->     style points and kills
  PlayerMixin: player damage   -------- hurt ----->     Arena.OnHurt: NewMovement.GetHurt
  Projectiles: arrows, fireballs --- shots ---->      Shots: a parryable stand-in per projectile
               sends it back   <------ parry ------     Patches: Punch.ActiveFrame parries one in reach
  StainMask + LevelRendererMixin: two depth copies a frame, so stains stay behind mobs (ultrakill_picture.fsh)
  V1Light: Minecraft's light at V1 --- light ---->      SceneLight: the Sandbox's lights and ambient follow it
  V1Light.onLightAt: light there <---- lightat ----     EnemyLight: enemies, props, gore ask where they are
  Teleports: the server moved Steve --- moved --->     Arena.OnMoved: V1 goes there
  Others: other players' V1s  <--- mypose / others --->  Puppets: this V1's pose out, the others' bodies drawn
```

### Online multiplayer (round 34)

Since round 34 the Minecraft half is split along Minecraft's own line between client and server, so any number of players can share a
world: the host's own world opened with Open to LAN (which Essential's invites and e4mc build on) or a Fabric server with the mod.

```
player A: ULTRAKILL <-127.0.0.1-> Minecraft client --+                     +-- Minecraft client <-127.0.0.1-> ULTRAKILL: player B
                                     client.ServerLink  ukpassthrough:to_server / to_client (JSON)  client.ServerLink
                                                     +--> server (the host's integrated server, or a dedicated one) <--+
                                                            server.ServerLink, V1Players, ServerHits, ServerPunches, ...
```

- **Each player's client** still runs its own link to its own ULTRAKILL on 127.0.0.1 (nothing of ULTRAKILL goes over the network), and
  everything that's only about what that player sees (blocks, mobs, projectiles, light, the picture, input, the camera) stays on the
  client as before.
- **What V1 does to the world** (hits, launches, pulls, parries, punches, the Jackhammer, slams, shattering, explosions, burning
  gasoline, the Sandbox arm's Destroy and Move, ULTRAKILL's own enemies, a totem, death and respawn, impact frames, game speed,
  Progression Mode's sales) goes from that client to the server as one custom payload, `ukpassthrough:to_server`, carrying a JSON
  message (`net.ModNet`). The client folds its own settings in first (damage and knockback scaled, each explosion's power and rule on
  blocks, a slam's size, how much a punch digs, the Jackhammer's pickaxe), so the server needs none of them. The server's half of each
  is in `server/` (`ServerHits`, `ServerParries`, `ServerPunches`, `ServerBlockBreaks`, `ServerExplosions`, `ServerFires`,
  `ServerArmTools`, `ServerUkEnemies`, `ServerRespawn`, `ServerTime`, `ServerProgression`, `Puppets`), and acts as the player who sent
  it. Until round 34 the client reached into the integrated server in its own JVM and acted as its only player (`getFirst()`).
- **What Minecraft does to a V1** (damage, healing, knockback, a mob's windup, a strike of the player's own weapon, a boosted
  projectile's hit, a splatter, the void, a hit's result, a hurt on that player's ULTRAKILL enemy, respawn, Progression Mode's P, the
  mobs in the air near it, the other V1s) goes from the server to that player's client only, as `ukpassthrough:to_client`, and the
  client passes it on to its ULTRAKILL (scaled by its own settings where it's damage). The mixins in `main` find that player from the
  event itself (the player hurt, the projectile's owner, the mob's target, the knocked mob's knocker, the enemy's owner).
- **Each player's V1 on the server** (`V1Players`): the client says whether V1 drives (`state`, on a change and every 2 s: also V1's
  death, the player's windup and reach balance settings, Progression Mode on or off and its P per point) and where V1's feet are
  (`feet`, every tick while it drives). Everything that asked `UKPassthrough.v1Driving` (the movement checks, no physics, damage to V1,
  mobs' reach and windups, shulker bullets, healing, knockback) asks `V1Players.driving(player)`, which on a client answers for its own
  player only.
- **The host's own client goes through the same messages** over its local connection, so single-player and shared worlds behave the
  same. A server without the mod answers nothing: V1 still moves for that player, but nothing reaches the world, and the status line
  says so; the server's `server` message carries its protocol (`ModNet.PROTOCOL`), whether players can hurt each other (the `pvp` game
  rule) and how many are on.
- **Other players' V1s** (`Others.java`, `server.Puppets`, `uk/src/Puppets.cs`): each client sends its V1's pose 20 times a second
  (from ULTRAKILL's `mypose`: feet, body place and rotation, camera, the Animator's state, the weapon, counts of jumps, shots, punches,
  coin tosses and weapon changes from patches on `PlayerAnimations`); the server hands each player the poses of the others within 128
  blocks (`others`), the client passes them to ULTRAKILL, which draws each as a copy of V1's own animated body (PlayerAnimations'
  object without its scripts, its Animator set as PlayerAnimations sets V1's, its chest, head and gun arm turned to the pose's camera,
  Minecraft's light on it), and Minecraft stops drawing those players (`EntityRenderDispatcherMixin`) while this player is V1.
- **Players as targets:** where the server says players can hurt each other, `mobs` lists other players too (flag 8), at their V1's
  feet from the newest pose; ULTRAKILL's weapons hit their stand-ins (no depth box: the V1 drawn there would be cut by it; the Whiplash
  pulls V1 to them, as to a heavy mob), and the server hurts them as the player's attack (Minecraft refuses it where the pvp rule or
  teams say no) at a fifth of a mob's damage, without Minecraft's melee knockback (the weapon's own force goes to that V1 instead).
- **Only while alone:** an impact frame freezes the server's world, and the game speed assist slows it, only while that player is the
  only one on (`ServerTime`); with others on, only that player's own picture stops.
- **Progression Mode** is kept by the world on the server, per player: the host's in `ukpassthrough_progression.json` as before, the
  others' in `ukpassthrough_progression/<their id>.json`.
- **Death messages:** a V1's death goes to everyone's chat as Minecraft's own (its combat tracker gets V1's damage) when more than one
  player is on.
- **Steve or V1 (round 35):** another player is drawn as V1 while it has V1 in control and as Steve while it has Steve. ULTRAKILL now
  says which other players it really draws (`{"t":"drawing","ids":[...]}` from `Puppets.SendDrawing`, on a change and once a second),
  and Minecraft leaves out only those (`Others.hidden`: on the server's list, confirmed by ULTRAKILL, this player is V1, and the
  picture is on the screen), so a V1 that couldn't be drawn here is seen as Steve instead of not at all.
- **Shared ULTRAKILL enemies (round 35):** every player's Sandbox enemies are entities on the server whatever the "fight Minecraft's
  mobs" setting (`ukenemies` now carries `fight`; with it off `UkEnemy.canBeSeenAsEnemy` is false and nothing of the mobs' hurts
  it). While another V1 is near (`Puppets.Count`), ULTRAKILL also sends how each enemy looks (`Ghosts.Look`: its spawnable's
  identifier, its root's and its EnemyIdentifier's places, rotations and scale, and each Animator's layers and parameters), which
  the client sends ahead of the list in messages of its own (`uklooks`, at most 25,000 characters each: the server takes 30,000).
  The server hands each player the other players' enemies within 128 blocks (`ServerUkEnemies.tickGhosts`: `{"t":"ghosts","g":[{"id":
  entity,"o":owner,...look}]}`), and their ULTRAKILL draws each as a copy of the same spawnable without scripts (`Ghosts.cs`, made as
  `Puppets` makes V1's; colliders, bodies, agents and sounds taken off, animation events off, lit by `EnemyLight`). The client puts
  those entities in its mob list (flag 16), so V1's weapons hit an invisible box there (no depth box: the copy is drawn); the server
  sends the hit on to the owner (`ServerUkEnemies.playerHit`: `ukhurt` with `"player":true`), whose ULTRAKILL takes it as damage
  from "enemy" (no style for the owner) and has the enemy go for that player; a kill comes back to the shooter (`ukkilled`,
  then `ghostkill`: the kill's style there). An enemy that dies sends its look once more with `dead` for half a second: the
  copies burst into gore. Launches and pulls on another player's enemy do nothing (its owner's ULTRAKILL moves it; the
  Whiplash pulls V1 to it as to a heavy mob), and ULTRAKILL's enemies don't attack each other's copies.
- **Whom ULTRAKILL's enemies go for (round 35, the user's rule: "the nearest player, or the last person who shot them provided
  they aren't actively attacking the other player"):** `Infighting.Decide` every frame: whoever hurt it last (a player: this V1
  or another's, or with fights on a Minecraft mob), else the nearest player with V1 in control (this V1 unless in creative; other
  players' stand-ins, flag 32, listed whatever the pvp rule; with pvp off, flag 64, V1's own hits on them stop there and do
  nothing), else with fights on the nearest mob, else nothing. A change waits while the enemy plays an Animator state that
  doesn't loop (an attack) and a target is kept at least 1 s, never more than 3 s. Its attacks on another player's stand-in
  carry what they'd do to V1 here (`v1`: SwingCheck2's and Projectile's own player damage, from the patches, else ten times
  the enemy damage), and that player's V1 takes that much as the enemy entity's mob attack (`ServerHits.hitPlayer`: v1 / 5 of a
  player's health, which its client turns back into V1's).
- **Shared shots and explosions (round 35c, the user: "make it so the other players gun shots and explosions are visible to both
  players"):** while others are on the world (the client's `ServerLink.tick` tells ULTRAKILL `{"t":"fxshare","on":...}` on a change
  and every 2 s: a server with the mod and more than one player), ULTRAKILL reports what flies and goes off in it, V1's and its
  enemies' alike (`SharedShots.cs`, from patches on the `Start` of `Projectile`, `Nail`, `Grenade`, `Cannonball`, `Coin`, `Harpoon`,
  `Chainsaw`, `RevolverBeam` and `Explosion`), at most 20 times a second as `{"t":"fx","n":[projectiles],"x":[ids gone],"b":[beams],
  "e":[explosions]}`. Each names the prefab it was made from (the "(Clone)" object's name, with child indices `e` when the script is
  on a part of it, and its object count `h` to tell same-named prefabs apart). A projectile goes in full when new and every second,
  and between those only when it's more than 0.4 units (plus 0.005 per unit a second of speed) off where its last record puts it:
  along its velocity, round the circle its velocity turns on (`t`, measured each physics step: sawblades round a magnet), falling if
  its body falls (`g`), from its body's position at the last physics step (between steps its object stands still or trails). One
  that came and went between two messages (a shotgun pellet) goes once afterwards with its life `l`. A beam goes with its line's two
  ends, an explosion with its place, scale and each Explosion's size and speed. The client sends them to the server (split under
  25,000 characters, nothing while alone), and the server straight on to every other player with the mod within 128 blocks with
  `o` (the name) and `f` (the entity) (`ServerShots`). Their ULTRAKILL finds the prefab among its loaded ones
  (`Resources.FindObjectsOfTypeAll` of that kind's script; prefabs only, never a live object) and makes a copy under a switched-off
  object with every script taken off but a few that only change its look (`Spin`, `RemoveOnTime`, `ScaleNFade` and so on), and its
  colliders and bodies: a projectile glides along its record and eases into each new one (8 units off or more: it jumps); a beam's
  line is set from its two ends with its muzzle flash, then thinned and dimmed as `RevolverBeam`'s own fade; an explosion keeps its
  `Explosion`, set `harmless` before it starts and its sphere switched off right after (`SharedShots.Exploded`, from the patch on
  `Explosion.Start`), so it grows, flashes, sounds and shakes the camera but hurts, pushes and breaks nothing (`Explosions` leaves
  harmless ones out), and its fancier parts are switched on as `ExplosionController` would, without lighting gasoline. Copies sit
  under "UKPassthrough Shared Shots", which the patches skip, so nothing is sent back. Measured (demo 51): every kind reached the
  guest and came back drawn; 258 records for 17 projectiles (5 sawblades bouncing and circling a magnet for several seconds made
  211 of them; before the turn and the physics steps were used, 1,055).

- **PvP as a setting (round 36, the user: "the pvp should be a toggle in the minecraft x ultrakill settings, if both players have it on
  they can hurt each other"):** ULTRAKILL x Minecraft Settings, Multiplayer, **PvP** (off by default). Each client sends it in `state`
  (`pvp`); the server keeps it per player (`V1Players.pvpOn`, off until the client has said; a player without the mod counts as on) and
  refuses any player's damage on another unless both have it on (`ServerPlayerMixin` on `ServerPlayer.canHarmPlayer`: V1's weapons,
  swords, arrows alike; the pvp game rule and teams still apply after it). The server's `server` message lists the players with it on
  (`pvpon`, entity ids), so each client lists another player for its V1's weapons only where both have it on (`ServerLink.pvpWith`;
  otherwise, while that player's V1 drives, with flag 64: its hits stop there). ULTRAKILL's enemies and Minecraft's mobs hurt everyone
  either way.
- **Coins and players (round 36):** Multiplayer, **Coins Hit Players** (on by default; `settings` → `coinplayers`). A coin's ricochet
  (and a punched coin) looks for enemies through its own `VisionQuery` predicates (`Coin.enemyQuery`, `punchEnemyQuery`, made in
  `Coin.Start`); a postfix on `Coin.Start` (`Patches.CoinsAndPlayers`) wraps them so another player's stand-in is left out when the
  setting is off, and always where there's no PvP between the two (flag 64), so a coin isn't spent on someone it can't hurt.
- **Steve's view (round 36, the user: "if one player switches to steve, the player who is steve should still be able to see all the
  ultrakill stuff and see the other player as v1"):** with V1 mode off (`Control.watching`), Minecraft sends its own camera each frame
  (`{"t":"eye","n":number,"p":[x,y,z],"r":[yaw,pitch,roll],"fov":deg,"pl":[feet],"look":[yaw,pitch]}` from `CameraMixin` at
  `calculateFov`'s return, at most 250 a second; since round 37 `p` and `r` carry Minecraft's hurt tilt and walking bob
  (`SteveCamera.withShake`, as `GameRenderer.bobHurt`/`bobView` would turn the view), `pl` is where Minecraft draws Steve's feet that
  frame and `look` where he looks, without the bob).
  ULTRAKILL (`SteveView.cs`) moves its main camera there while it draws, as `ThirdPerson` does, with Minecraft's field of view, the
  first-person arms and guns left out and the HUD camera drawing nothing; `Layering` leaves the HUD canvas out (`Hud`), and the picture
  goes to Minecraft as while V1 drives, its slot carrying the camera and its number (flag 8). Minecraft shows it over the world
  (`Control.picture`), draws the world from the camera the shown picture was drawn from (Picture Sync, as for V1), leaves out the other
  players ULTRAKILL draws as V1 (`Others.hidden`), and keeps the blood off Steve's hand. The world's bob stays cancelled, as for V1
  (the bob is in the picture's camera, and the world is drawn from that); the held item's own bob is kept (`GameRendererMixin`, only
  outside `renderItemInHand`), and the nausea wobble is left alone. The picture isn't drawn over the held item: `StainMask` copies the
  hand's depth each frame the picture shows and `FrameOverlay` draws the picture with `PIPELINE_HAND` (`HAND_MASK` in
  `ultrakill_picture.fsh` discards where the hand is) while Steve watches (round 37; before it, enemies showed through the hand).
  Players Minecraft draws itself are their own model's cubes in ULTRAKILL's depth, as posed that frame, so ULTRAKILL's things behind
  them stay behind them (round 37; round 36 had two boxes per player, a little too big). `LivingEntityRendererMixin` hooks the
  `submitModel` call in `LivingEntityRenderer.submit`: for an `AvatarRenderState` (any player, this one in third person too) it runs
  the model's `setupAnim` and `PlayerShapes.capture` walks the posed `ModelPart`s (`ModelPart.visit`; the hat, jacket, sleeve and
  trouser layers left out). `PlayerShapes.flush` sends them once a frame from `GameRendererMixin` (`{"t":"shapes","b":[id, n, then
  10 numbers per cube: centre, turn as a quaternion, size, in blocks]}`), and `Mobs.OnShapes` makes depth-only cubes (the rotation
  mirrored for the x flip as (x, -y, -z, w)); they go 0.3 s after the last `shapes`.
  Meanwhile V1 waits frozen at Steve's feet (`Arena.UpdateHolding`, at `pl` each frame since round 37; before round 36 it waited where
  V1 mode went off) and looks where he looks: what ULTRAKILL plays is heard from there, its blocks are around him, its enemies sleep by
  his distance, and since round 37 it stands in for him in fights (below). V1's footsteps and landing checks are skipped
  (`NoV1FootstepsForSteve`, `NoV1LandingForSteve`): put there every frame, it "landed" every frame, and Steve heard V1's landing sound.
- **Steve fights ULTRAKILL's enemies (round 37, the user: "enemies should be able to attack steve, and steve should be able to attack
  them", "steve should be able to parry ultrakill enemy attacks and projectiles just with a left click punch with any item"):**
  - *They hurt him:* the frozen V1 is their target as V1 always is (`Infighting` treats it as V1; the navmesh is kept up while Steve
    plays, `SandboxTools.KeepNavmesh`). A hit on it doesn't hurt V1: the `GetHurt` prefix in `Patches` hands it to
    `Arena.SteveHurt`, which sums them and sends `{"t":"stevehurt","amt":V1's damage,"by":enemy,"explosion":bool}` at most 10 a second
    (`FlushSteveHurt`, the attacker from `Infighting.AttackerOfV1`). The client passes it to the server (`ServerLink`), and
    `ServerHits.onSteveHurt` hurts the player by V1's damage / 5 (`V1_PER_HEALTH`, V1 has 100, Steve 20) as a mob attack (or an
    explosion) from the enemy's `UkEnemy`: armour, shields, the hurt cooldown and totems work as for any mob.
    Another player's ULTRAKILL enemies hit him as they hit another V1 (`hit` on his stand-in; `MobStream` flag 32 is on every other
    player now, V1 or Steve).
  - *He hurts them:* `UkEnemy.isPickable()` is true on the client while V1 isn't driving, so Minecraft's crosshair and attack find it,
    and `canBeHitByProjectile()` lets arrows and tridents hit it. `UkEnemy.hurtServer` takes a player who isn't driving (whatever the
    owner's fights setting), and `ServerUkEnemies.hurt` sends the owner `ukhurt` with `player:true` and `by`; the owner's client adds
    `self` when it's its own player, and `Infighting.OnHurt` then makes V1 (-1) the one who hit it.
  - *He parries:* a left click (`MinecraftMixin` at `startAttack`, any item) sends `{"t":"steveparry"}`; `SteveParry.OnClick` switches
    the standing-in V1 to the Feedbacker if needed and starts its punch with damage 0 and no whoosh, from his eyes along his look.
    For `Window` (0.3 s) the punch is Steve's: it digs no block (`PunchMinecraftBlocks`), uses or hits no Minecraft mob
    (`FeedbackerUsesMobs` → `MayLand`: only ULTRAKILL's own enemies), and a held item doesn't stop it. So it parries what ULTRAKILL's
    punch would: a projectile in reach (ULTRAKILL's and Minecraft's, `Shots`), a melee attack while the enemy can be parried, or a
    punch that landed just before (ULTRAKILL's `parryFramesLeft`). `NewMovement.Parry` is patched: while Steve, it sends
    `{"t":"steveparried"}` and the server heals him 4 (`STEVE_PARRY_HEAL`), and only a parry's impact frame reaches Minecraft
    (`HitStops`, `SteveParry.Parrying`). V1's own arm comes back when V1 mode is on again (`SteveParry.Update`).
    Since round 38 the punch is quiet: its environment mask is empty while it's Steve's, so it never meets a floor or wall (no thud,
    dust or shake on the ground), and `SteveParry.Land` takes `PunchSuccess`'s place: on an enemy's tagged part (or an Idol or
    Deathcatcher), not through a wall, `DeliverDamage` with the punch's hitter, no damage and no push, and none of the punch's heavy
    hit, hitstop (it held ULTRAKILL still for 0.1 s at each click, an enemy knocked up with it), shake or jab.
  - *His kills (round 38):* the server marks his hits (`ukhurt` with `steve`). Minecraft's knockback is about a Feedbacker punch's force
    there, and ULTRAKILL throws a dying Filth-type body with ten times a hit's force, so a Stray's body flew 53 blocks; a killing blow of
    his (`Infighting.Lethal`) on a Filth-type gives a tenth of the push (`SteveKillPush`), what a living one gets. A body that goes limp
    while V1 mode is off stops meeting the standing-in V1's colliders (`Patches.BodiesPassSteve`, `Infighting.PassV1`): frozen and put
    at his feet each frame, it shoved a body hard when walked into. "steve's kill: of its … parts …" says how far each body went.
- **Enemies handed over (round 36, the user: "when one player spawns an ultrakill enemy, if that player dies the enemy will disappear
  even if the other player is fighting the enemy"):** first, V1's restart (R) reloaded the whole Sandbox, every enemy with it:
  `StatsManager.Restart` reloads the scene when there's no current checkpoint, and the mod never touches the Sandbox's. The restart patch
  (`Patches.RespawnAtMinecraftsSpawn`) now makes `DefaultSandboxCheckpoint.checkpoint` current, as ULTRAKILL's `SandboxSaver.Clear`
  does, and saves the blood stains just before (the checkpoint's `OnRespawn` loads the ones saved at its activation, which never
  happened; without it every later stain threw in `BloodstainParent.RemoveStain`), so enemies and blood stay through a death. Second,
  each player's ULTRAKILL has Minecraft's blocks only around its own V1 and puts its enemies to sleep 72 blocks from it (round 33,
  `EnemyKeeper`): a respawn at a far world spawn left them asleep there, gone for everyone. Now the server (`ServerUkEnemies.tickHandovers`, every half second) tells each owner which of
  its enemies another player's living V1 is within 48 blocks of (`{"t":"watched","ids":[...]}`): those don't sleep and their looks go out
  (`EnemyKeeper.Watched`, `Infighting.Send`). If the owner's V1 is then more than 64 blocks across or 36 up or down from one, or the owner
  leaves, the server hands it to the nearest V1 watching it: that player's ULTRAKILL makes it from its look as the Sandbox arm would, with
  the health it had there (`{"t":"adopt","look":{...,"hp"}}`, `Infighting.OnAdopt`; the health set a frame after it starts), and the
  owner's lets its own go quietly (`{"t":"release","id"}`, `Infighting.OnRelease`); the server doesn't make an entity from the owner's
  lists for that id for 2 s. From then on it's the new owner's enemy.

- **Messages** are JSON with a type field `t`, plus binary messages for blocks:
  - `hello`: each side, once per connection; carries the protocol version.
  - `ping`/`pong`: once a second each way. A link silent for 3 s counts as lost.
  - `say`: a line of text for the other side's player.
  - `world`: Minecraft opened a world or changed dimension; carries the player's spot.
  - `player`: the player's feet, 10 times a second.
  - `unload`: sections ULTRAKILL can drop.
  - `mode`: V1 mode on or off (F7). `view`: Minecraft's window size.
  - `in`: keys, mouse buttons, wheel and mouse movement for V1.
  - `cam`: V1's camera, feet and velocity, from ULTRAKILL.
  - `mobs`: the living things within 48 blocks, every tick. `hit` / `hitres`: a V1 hit on one and
    Minecraft's answer. `hurt`: the player's damage, for V1, with the entity that hit (`src`).
  - `shots`: arrows and fireballs within 24 blocks, every tick. `parry`: V1 parried one; Minecraft sends it
    back along the aim in the message. `hurt` also says whether the hit came from a projectile (`proj`).
  - `light`: Minecraft's light colour where V1's camera is, when it changes (and once a second).
  - `cam` carries the world id it belongs to (`w`), so Minecraft drops one from before a dimension change.
  - `moved`: Minecraft moved Steve within the world (an end gateway, `/tp`), with a move id; `cam` carries the
    last move id ULTRAKILL heard of (`m`), so Minecraft drops one from before the move.
  - `persp`: Minecraft's perspective (first person, behind, in front) and how far back its camera goes. In third
    person `cam` also carries the camera the picture was drawn from (`c`).
  - `respawn` / `respawned`: V1 died and came back; Minecraft's respawn point. `fire` / `hot`: burning gasoline and
    Minecraft's fire near V1. `pull`, `oil`: the Whiplash and gasoline on mobs.
  - `boom` (protocol 6): ULTRAKILL's explosions this frame, centre and radius in blocks; Minecraft breaks the blocks
    with its own explosion (`Explosions.java`). `push`: a Minecraft explosion or a knockback pushed the player, and V1
    gets it.
  - `body` (protocol 7): the player's effects for V1 (speed, jump, gravity, movement efficiency, Levitation, Slow
    Falling, a totem in hand), on a change. `heal`: the player's healing, for V1. `totem`: V1 would have died, and
    Minecraft uses the totem. `hurt` carries `nonlethal` for poison. Both sides: `PlayerRules`.
  - `punch` (protocol 8): a fist on Minecraft's block; Minecraft uses or digs at it (`Punches.java`). `use` (protocol 9):
    the Feedbacker on a mob Minecraft marked in `mobs` (villagers, pets), as a right click.
  - `held` (protocol 10): what V1's blue hand holds now (`k`: `block` with its model and textures, `item`, or `none`) and
    a number for it (`id`). `hand`: ULTRAKILL's punch key down or up while V1 holds something; Minecraft holds its attack
    or use key that long. `letgo`: ULTRAKILL emptied the hand (a Knuckleblaster punch, an arm change). `swing`: Steve's
    arm swung with a block (placing it), so the blue arm jabs. Minecraft: `V1Hand`, `V1Inventory`, `HeldModel`;
    ULTRAKILL: `Hand.cs`.
  - `portrait` (protocol 11): an inventory that draws the player is open (its box's size in pixels, Minecraft's scale
    there, the mouse's angles from the box's middle), or closed; ULTRAKILL draws V1's body for it and sends the
    picture back through the shared memory. Minecraft: `Portrait`, `InventoryScreenMixin`; ULTRAKILL: `Portrait.cs`.
    `strike`: Minecraft's own weapon in V1's hand hurt a mob (how much, killed or not, the weapon's kind); ULTRAKILL
    sprays blood, freezes and shakes for a moment and adds style points (`MobHits.struck`, `Mobs.OnStrike`).
  - `windup` (protocol 12): a mob's melee hit on V1 is winding up (it lands in `ms` unless parried; `MeleeWindups.java`);
    ULTRAKILL shows its parry flash on the mob, and a Feedbacker punch meanwhile is a `hit` with `parry`, which cancels it.
    `launch`: a push without damage on a mob (the ground slam's shockwave, a rocket landing beside it), which Minecraft
    applies as a hit's force (and, since round 18, shows at once: `Launches.java`). Mobs reach V1 half as far as Steve,
    from V1's newest position (`MobReach.java`, `MobMixin`).
  - `pointer` (protocol 13): one of ULTRAKILL's own menus wants a pointer (the Sandbox arm's spawn menu, the alter menu,
    the cheats and pause menus: the cursor is unlocked there); Minecraft lets go of its mouse and `in` carries `p`, where
    its cursor is on the window (0 to 1 from the top left), which ULTRAKILL's virtual mouse takes as its position
    (`Control`, `MouseHandlerMixin`, `InputFeeder.PointerMode`). `erase` and `carry`: the Sandbox arm's Destroy on a
    Minecraft block or mob, and its Move carrying and throwing a mob (`ArmTools.java`, `SandboxTools.cs`).
  - `ukenemies` (protocol 14): ULTRAKILL's own living enemies, 20 times a second (id, feet, width, height in blocks), each
    an invisible `UkEnemy` entity in Minecraft for its mobs to target and hit. `ukhurt`: something in Minecraft hurt one
    of them (the damage, the attacker, a push), for ULTRAKILL. A `hit` from one of them on a mob's stand-in has the
    hitter `enemy` and `by`, its id (`Infighting.cs`, `UkEnemies.java`). `body` carries `gm` (protocol 15), the player's
    game mode, for whom those enemies go for. `shots` carries `own` and `age` for each projectile and `parry` carries `boost`
    (protocol 16): the player's own projectiles are boosted, as ULTRAKILL's projectile boost (`Shots.cs`, `Projectiles.java`).
    `boostboom` (protocol 17): a boosted projectile hit something; ULTRAKILL makes its parried-projectile explosion there
    (`ProjectileMixin`, `Shots.OnBoostBoom`). `armout`: the blue arm is out punching for a moment, so Minecraft doesn't draw
    the held item (`V1Hand`).
  - `lightat` (protocol 18): ULTRAKILL asks for the light at its enemies, props and gore (`p`: id and a point each, a few
    times a second) and Minecraft answers with its lightmap colour there (`c`: id and colour each; `EnemyLight.cs`,
    `V1Light.onLightAt`). Since protocol 18 the camera's roll goes as Unity has it, not flipped.
  - `slam` and `shatter` (protocol 19): V1's slam landed on the blocks (its feet, how far it fell slamming), and a beam,
    cannonball or drill struck a block (a point just inside it). Minecraft breaks glass and ice at once and cracks soft
    blocks halfway, breaking them on a second slam or a slam from 20 blocks up (`BlockBreaks.cs`, `BlockBreaks.java`), in a
    rough circle about 2 blocks round. Glass and ice carry a block trait (32) so beams go on through them at once.
  - `settings` (protocol 20): the settings menu's values ULTRAKILL needs (blood stains, potato level, all weapons, explosion
    strength, glass, enemy size, fights, the third-person camera, Minecraft's light), on every connection and after each change
    (`ModSettings.java`, `Settings.cs`; the third-person camera and explosion strength were the plugin's BepInEx config before).
    `ukprefs`: ULTRAKILL's volume, sensitivity, field of view and screen shake, for the menu; `ukpref` sets one, `ukreset` puts
    them back as ULTRAKILL started. `ukoptions`: ULTRAKILL opens its pause menu's options. `pointer` carries `paused` (ULTRAKILL's
    pause menu is up), and Minecraft's world pauses with it (`GuiMixin`). Potato mode and blood stains off reach ULTRAKILL's
    graphics through patches on `PrefsManager.GetFloatLocal`/`GetBoolLocal` (nothing is written to its files), and give all
    weapons through a patch on `GameProgressSaver.CheckGear` (the save is never written).
  - `askbinds` / `binds` (protocol 22): ULTRAKILL's keys for the controls guide (`ControlsScreen.java`, `Settings.SendBinds`).
    In creative V1 takes no damage (a prefix on `NewMovement.GetHurt` and `ForceAntiHP`), and ULTRAKILL's enemies leave it alone
    with or without fights.
  - `speed` (protocol 21): ULTRAKILL's game speed assist (1 without major assists); while V1 plays, Minecraft's world ticks that
    much slower (`GameSpeed.java`, `Assists.cs`). Auto-aim takes the mobs' stand-ins too (a patch after
    `CameraFrustumTargeter.Update`).
  - `hammer` (protocol 23): the Jackhammer's strike met the blocks (V1's eyes, its aim, its reach of 4 blocks; a patch before
    `ShotgunHammer.ImpactEffects`); Minecraft mines the block there as with an iron pickaxe (`Punches.AfterHammer`,
    `Punches.java`). `terminal` (protocol 25): ULTRAKILL opens its Sandbox's shop terminal screen as a menu on the overlay camera,
    Minecraft's cursor its pointer (`Terminal.cs`; mouse clicks reach its ControllerPointer buttons through `TerminalClicks`);
    what it equips is caught before it reaches ULTRAKILL's files (patches on `PrefsManager.SetInt`/`SetString`) and goes to
    Minecraft as `loadoutset` (`Loadout.cs`, `ModSettings.onLoadoutSet`); it comes back with `settings` (`loadout`, `order`), and
    ULTRAKILL's `weapon.*` preferences read as it says while the mod runs (patches on `PrefsManager.GetInt`/`GetString`). Buying is
    off (patches on `VariationInfo.UpdateMoney` and `WeaponBought`).
  - `progress` / `spend` (protocol 26): Progression Mode (round 28). Minecraft keeps each world's P and bought guns
    (`Progression.java`; an orb's experience becomes P through `ExperienceOrbMixin` and a hook at the head of
    `Player.giveExperiencePoints`) and sends them; ULTRAKILL's gear checks, money and terminal follow them (`Progression.cs`: patches
    on `GameProgressSaver.CheckGear`/`GetMoney`/`AddMoney`/`AddGear`, `ShopCategory.CheckGear`, `VariationInfo`), and each sale comes
    back as `spend`.
    ULTRAKILL's enemies' ground checks are kept honest on the blocks (`EnemyGround.cs`, after `GroundCheckEnemy.Start`; since round
    38 a check whose bottom is inside a solid block holds that block's section, `EnemyGround.Buried` with `BlockWorld.SolidColliderAt`:
    the blocks are only their faces, so an enemy standing with its feet exactly on a top face touched nothing, "fell" and stood in its
    falling pose for good), and the
    Sandbox's navmesh is built for steps of a block (a patch after `NavMeshSurface.GetBuildSettings`) and, while enemies that walk
    on it (those with a `NavMeshAgent`) are about, built again at most every 2 s when blocks near one of them change or one of them
    (or V1) nears its edge (`SandboxTools.KeepNavmesh`; round 28b: rebuilding for every change hitched ULTRAKILL 60 to 100 ms every
    few seconds). Since round 31 its volume is fitted around V1 and those enemies (32 blocks beyond them sideways) at each build
    instead of only growing, and fliers like Gabriel don't count: each build hitches the frame after it starts by how much it reads,
    which during V2's and Gabriel's fights (their explosions change blocks) was 50 to 100 ms every 2 s; now about 5 to 8 ms.
  - Protocol 27 (round 29): `died` (V1 died: Minecraft drops the player's items as a death does, `Respawn.onDied` through the
    invoker for `LivingEntity.dropEquipment`, and the player picks nothing up until V1 comes back, `PlayerMixin.touch`); `player`
    carries `sky` (how many blocks the player could rise), and V1 falls in from up to 30 of them when a world opens, landing with
    the Sandbox start pit's sound at full health (`Arena.DropIn`, `UpdateDrop`, `FullHealth`); `settings` carries `cheats` (Cheats
    in Survival: otherwise ULTRAKILL's cheats and the Sandbox arm only in creative, `Cheats.cs`, a patch before
    `CheatsController.ProcessInput`) and `colors` (the terminal's gun colours, kept in the mod like the loadout: patches on
    `PrefsManager.SetBool`/`SetFloat`/`GetBool`/`GetFloat`; give all weapons also answers `HasWeaponCustomization` and the presets'
    secrets). The Knuckleblaster's blast (weapon `heavypunch`) reaches Minecraft's blocks at a quarter of its size
    (`Explosions.KnuckleblasterShare`). The terminal menu keeps its 3D gun previews on their own layer, for its preview cameras.
    Released off the inventory window, a dragged item is thrown (`V1Inventory.onRelease`, `hasClickedOutside`). Round 29b:
    `loadoutset` carries `seq` (ULTRAKILL's count of its loadout changes, at most ten sends a second) and `settings` carries `lseq`
    (how many of them Minecraft has): settings sent before the latest change leave the loadout alone. The terminal menu pauses both
    games (`OptionsManager.paused`, and Minecraft's world through `pointer.paused`) and keeps V1's gun put away while open; it comes out
    as the menu closes. Progression Mode's progress is also saved as the world closes (`ServerLifecycleEvents.SERVER_STOPPING`).
    Round 29c: the stain mask's terrain copy is the solid layer only (`LevelRendererMixin` draws it, copies, then the cut-out layer:
    grass, flowers, crops, with a copy of its own); the status line goes below boss bars (`BossHealthOverlayAccessor`). Round 29d:
    before the stain pass, `StainMask.compose` (`stain_keep.fsh`) turns the three depth copies into how much blood each pixel takes
    (none on mobs, all on the ground, on a plant by how far it stands in front of the ground behind it: all within 1.5 blocks, none past
    3), so plants standing in blood are bloody and the ones far in front of it aren't.
  - Protocol 28 (round 30): `boom` carries `k`, each explosion's kind (`Explosions.KindOf`: the enemy flag, the explosion's weapon,
    where a grenade or cannonball went off this frame or two before (patches before `Grenade.Explode` and `Cannonball.Explode`), the
    weapon it came from), for its size and its rule on blocks in Minecraft (`Explosions.Kind`, `Explosions.tier`, a damage calculator of
    its own per explosion); the Knuckleblaster's quarter is now that kind's default size there. `settings` carries `prices`
    (Progression Mode's gun prices, `Progression.Price`) and `parry` (parry damage, `Mobs`). Safe Building is Minecraft's alone
    (`PlacedBlocks.java`: `BlockItemMixin` marks a placement, `LevelMixin` sees the outermost `Level.setBlock` calls during it and
    forgets a block when air, a fluid or fire takes its place; `FireBlockMixin` keeps gasoline's fire, and the fire spread from it, off
    the placed blocks).
  - Protocol 29 (round 32): `keep` (ULTRAKILL to Minecraft): the sections its own enemies within 128 blocks of V1 are in, when they
    change (and every 2 s while there are any); Minecraft sends the 3x3x3 sections around each of them as well, so a boss left
    behind or below V1 still has ground (`EnemyKeeper.cs`, `BlockStream.onKeep`).
  - Protocol 30 (round 33, players' reports): `stop` (ULTRAKILL to Minecraft): one of ULTRAKILL's impact frames (`TimeController.HitStop`
    and `TrueStop`: parries, heavy hits, the Jackhammer) started or got longer, and how long; Minecraft freezes its world that long as
    `/tick freeze` does, the client's tick rate manager and frame timer at once and the server's too (`HitStops.cs`, `HitStops.java`).
    `splat`: a light mob V1 knocked into the air (a hit's push, a launch, the Whiplash) landed going down at 1.1 blocks a tick or more
    and died of it, as ULTRAKILL's husks splatter landing at 50 units a second; ULTRAKILL shows its splatter of gore and "SPLATTERED"
    (`Knocked.java`, `Mobs.OnSplat`). `void`: the player took the void's damage while V1 drives; V1 dies, in creative too (`Arena.OnVoid`;
    until round 33 V1 was put back at the player's spot under the world, four times a second). In `mobs`, flag 4: the mob is in the
    air off its feet, as the server has it (`Knocked.inAir`); a rocket that hits one goes off as ULTRAKILL's big red explosion
    (`Grenade.Collision` asks for an enemy's ground check off the ground, or one that has just appeared: the stand-in counts as just
    appeared while in the air), and kills there score ULTRAKILL's air bonuses (FIREWORKS, AIR SLAM, AIRSHOT, JUGGLE).
  - Also round 33: a mob the Whiplash pulls is stunned (its AI waits, `MobMixin`) until it has landed and 0.75 s more; electricity on a
    stand-in with nails, magnets or water runs ULTRAKILL's own conduction (`Mobs.Conduct`: the nails light up, burst out, the shock
    jumps on and "CONDUCTOR"); ULTRAKILL's fire sprite isn't drawn on mobs (Minecraft draws their flames; the mob's depth box cut a
    box out of the sprite); shulker bullets hit V1 (they skip anything without physics, which the player is while V1 drives:
    `ShulkerBulletMixin`); V1's body in third person keeps its gun's custom colours under Minecraft's light (`ThirdPerson.Tint`); and
    ULTRAKILL's own enemies more than 72 blocks across or 40 up or down from V1 go to sleep (switched off where they are) until V1
    comes within 60 and 28 again (`EnemyKeeper.SleepAndWake`), as past that ULTRAKILL has no blocks between them and V1.
  - Protocol 31 (round 34, online multiplayer): `mypose` (ULTRAKILL to Minecraft, 20 times a second while V1 plays) and `others`
    (Minecraft to ULTRAKILL, the other V1s near this player); `mobs` flag 8 (another player, only where players can hurt each other).
    Everything else between the two games is as it was: the change is between Minecraft's client and its server (above). The shared
    memory's name takes the link's port when it isn't 25600 (`Local\UKPassthroughFrame-25601`), so two games on one PC (the test) don't
    read each other's picture.
  - Protocol 32 (round 35; the client-server `ModNet.PROTOCOL` 2): `cam` carries `f` (ULTRAKILL's frame, for the camera of the shown
    picture); `drawing` (ULTRAKILL to Minecraft: the other players' V1s it draws); `ukenemies` always (not only with fights on) with
    `fight` and, while other V1s are near, `look`; `ghosts` (Minecraft to ULTRAKILL: the other players' enemies to draw) and
    `ghostkill`; `ukkilled` (ULTRAKILL to Minecraft); `ukhurt` with `player`; `hit` with `v1` (an enemy's attack on another player's
    V1); `mobs` flags 16 (another player's ULTRAKILL enemy), 32 (another player with V1 in control) and 64 (players can't hurt each
    other here). Between client and server: `uklooks`, `ukkilled`, `ghosts`, `ghostkill`.
  - Protocol 33 (round 35c; `ModNet.PROTOCOL` 3): `fx` both ways (ULTRAKILL's shots and explosions, and other players' with `o` and
    `f`) and `fxshare` (Minecraft to ULTRAKILL: others are on); between client and server `fx` both ways.
  - Protocol 34 (round 36; `ModNet.PROTOCOL` 4): `eye` (Minecraft to ULTRAKILL: Steve's camera), picture slots with flag 8 and the
    eye's number, `settings` with `coinplayers`, `watched`, `adopt` and `release` (enemies handed over); between client and server the
    `server` message's `pvpon`.
  - Protocol 35 (round 37; `ModNet.PROTOCOL` 5): `eye` with `r` of three angles, `pl` and `look`; `shapes` (replacing round 36's
    `bodies` and the eye's `body`); `steveparry` (Minecraft to ULTRAKILL), `stevehurt` and `steveparried` (ULTRAKILL to Minecraft, and on
    from client to server); `mobs` flag 32 on every other player; `ukhurt` with `self`. Round 38 added `steve` to `ukhurt` (both
    ways, without a new number: an older side leaves it out).
  - Slow frames: both sides log frames over 50 ms with the mod's own parts of them, and a line every 10 s (`Lag.cs`, `Lag.java`;
    "lag:" in ULTRAKILL's `LogOutput.log` and Minecraft's `latest.log`). Since round 32 the summary lines also say how many
    sections were sent (Minecraft) and how many arrived and were built, and what that cost (ULTRAKILL).
  - `debug`: test aids for the plugin (`RenderProbe.cs`), sent by `fake_mc.py`.
- **Blocks** go as 16x16x16 sections (`SectionEncoder.java` documents the layout). Each block is described
  by its collision shape: empty, a full block, or boxes (slabs, stairs, fences), and by its water or lava and
  the height of its surface (protocol 4). Water and lava aren't solid. Since protocol 7 each section also says what its
  blocks do to movement (`BlockTraits.java`: Minecraft's friction, speed and jump factors, bounce, how much cobwebs and
  the like hold back, and what can be climbed or is a bubble column), and ULTRAKILL applies it around each of V1's
  physics steps (`PlayerRules.cs`).
  - Minecraft sends the sections within 64 blocks across and 32 up and down of V1 (of Steve, until V1
    exists), nearest first, and those around ULTRAKILL's enemies (`keep`, above).
  - A changed section is resent in the same tick, unless it comes out the same as it was last sent (a crop growing). Light
    updates don't count as changes (until round 32 they did, through `ClientLevel.setSectionDirtyWithNeighbors`).
- **In ULTRAKILL** each section becomes one mesh: the exposed faces of full blocks merged into rectangles,
  plus the boxes of partial blocks. It's a MeshCollider on the Environment layer, so ground checks,
  wall-jumps, slams and bullets treat it as level geometry. V1's own `ClimbStep` walks it up one-block
  steps. ULTRAKILL's ground checks only drop a collider when Unity says they left it, and Unity says nothing when a
  section's mesh is replaced or V1 is put somewhere else: a ground check that held a rebuilt section looks again
  (`BlockWorld.RecheckGround`, round 13b), and so does one that holds a section it no longer reaches
  (`KeepGroundHonest`, round 24), or V1 could stand on air and jump there again and again. The blocks are only their outer
  faces, so nothing pushes V1 out of them: V1's feet inside a full block (ULTRAKILL's noclip turned off underground) lift it
  to the first free space above (`LiftOutOfBlocks`, round 24c).
  - Round 32 (the Nether's stutter, measured with demo 44): building is cheap and happens once where it can. `Mesher` reads the
    section and its neighbours' layers into one padded grid; a partial block's faces against a full block or a covering box are left
    out and its whole-block tops and bottoms merged (a soul sand section was 24,000 vertices). A section sent again unchanged is left
    alone; a neighbour is built again only if what's beside its own blocks along the border changed (`BlockWorld.MarkNeighbours`,
    `BorderChanged`), and not when far sections are let go; away from V1 a neighbour that hasn't come counts as solid (next to V1 as
    open). Each collider is cooked on a worker thread (`Physics.BakeMesh`) and goes in when it's ready, the old one staying meanwhile.
    Flying through the Nether at 20 blocks a second, building went from about a fifth of ULTRAKILL's frame to about 3%.
  - The Sandbox's navmesh reads only each section's faces that look up or down (a second mesh per section, `BlockWorld.NavSource`,
    a patch after `NavMeshSurface.CollectSources`): a third of the vertices, and each rebuild's first frame no longer climbs to
    20-50 ms with a boss in the Nether.
- **ULTRAKILL's own enemies on Minecraft's blocks** (round 32, `EnemyKeeper.cs`): an enemy whose section, or the one under it, has no
  collision yet is held where it is until it has (one walking its navmesh is left to it); one that still gets below the world is
  put back where it last stood; on a dimension change they come along, each where it was from V1. Minos Prime's mid-air beam and
  dive and Sisyphus Prime's dive move the boss to where a ray hit without looking whether it hit; in the open, a ray that meets
  nothing ends against an invisible wall past V1 instead of putting the boss at Unity's 0, 0, 0 (a transpiler on
  `MinosPrime.AirRaycastAttack` and `SisyphusPrime.DropAttackActivate`). An enemy stuck inside blocks goes to the nearest free space
  above or below (`EnemyGround.LiftOutOfBlocks`), and Minecraft's lava doesn't take enemies into ULTRAKILL's water code (its
  bubble effect for them is missing there, which threw and broke the effects pool). The world closing takes ULTRAKILL's enemies
  with it.
- **Coordinates:** 1 block = 2 ULTRAKILL units (V1 is 3.5 tall, so 1.75 blocks). Minecraft x is mirrored
  into Unity's left-handed space, with the origin near where the player started (`Coords.cs`).
- **Input (stage 3):**
  - Minecraft's keyboard and mouse handlers hand keys, buttons, the wheel and raw mouse movement to
    `InputForwarder`, which sends them once a frame. Keys are SDL scancodes, which Minecraft 26.3 uses.
  - The plugin feeds them into a virtual keyboard and mouse in Unity's Input System (`InputFeeder.cs`), so
    ULTRAKILL's own key bindings and mouse sensitivity apply.
  - While V1 mode is on and Minecraft has the focus, ULTRAKILL's physical keyboard and mouse are switched
    off, and its input keeps working in the background.
  - Tab into ULTRAKILL and its own keyboard and mouse work again, so you can play V1 right there while
    Minecraft keeps following. While linked, Minecraft doesn't pause when it loses focus (`MinecraftMixin`;
    the setting itself is untouched).
- **Camera (stage 3):**
  - Right before each frame renders, the plugin sends V1's camera (position, yaw, pitch, roll, vertical
    field of view), feet and velocity, up to 250 times a second. Yaw, pitch and roll are Unity's euler angles as they
    are: the x mirror flips roll and Minecraft's camera, looking down -z, flips it back (until round 22 roll was sent
    flipped, which turned Minecraft's world under the picture when the over-the-shoulder camera tilted, looking down).
    `{"t":"debug","what":"camera","check":1}` adds ULTRAKILL's own camera directions, and Minecraft logs how far its
    camera is off them.
  - Minecraft renders from that camera (`CameraMixin`) and hides Steve's hand. Since round 35 it's the camera of the picture
    it shows that frame, not the newest (see "Picture" below).
  - It also keeps Steve's body on V1's feet with physics off (`PlayerFollow`, `PlayerMixin`). His body
    always reports standing on the ground, so V1's jumps add no fall damage.
  - The server's movement checks are skipped only while V1 drives (`ServerGamePacketListenerImplMixin`); the
    world's game rules aren't changed.
- **Picture (stage 4):**
  - While V1 plays, ULTRAKILL's main camera clears to transparent black instead of drawing the sky.
  - The blocks are drawn into the depth buffer only (ULTRAKILL's `Standard` shader with blend zero/one,
    drawn first). So they're invisible, but anything behind them stays hidden, as it would be behind
    Minecraft's real blocks.
  - The picture is ULTRAKILL's own low-resolution frame (`PostProcessV2_Handler.mainTex`: world effects,
    arms, weapons and the HUD camera's canvases). An extra camera copies it and draws the HUD canvas
    (normally a screen overlay) on top (`Layering.cs`). ULTRAKILL's colour effects (palette, dithering,
    vignette) are left out.
  - Each frame is read back without stalling and written to the shared memory `Local\UKPassthroughFrame`.
    That's three slots with a sequence number each, and the camera pose it was rendered from
    (`SharedFrame.cs` documents the layout, version 4). Each slot holds the picture and, apart from it, the
    blood stain plane (one byte a pixel) and, while there is any, the gasoline plane (RGBA, half size). After the
    slots, three small slots of their own hold V1's picture for the inventory (`Portrait`, at most 512 pixels square).
  - **The world and the picture from one camera (round 35, the user's report: blood stains and ULTRAKILL's enemies slid
    over Minecraft's world when ULTRAKILL ran slowly).** A picture reaches Minecraft a few of ULTRAKILL's frames after the
    camera message for the same frame (the readback), and Minecraft drew its world from the newest camera: at 30 fps the
    picture sat 5.5 degrees off the world while turning (up to 9) and half a block while strafing. Now `FrameOverlay.beforeWorld`
    (from `CameraMixin`, as Minecraft sets its camera, before it draws the world) takes the newest picture first and the camera
    is the one its frame was drawn from: the camera message carries ULTRAKILL's frame number (`f`), `V1State` keeps the last
    32 poses, and `V1State.forFrame` finds the slot's frame among them (its newest pose at or up to 4 frames before it, none
    from before a teleport or world change, none if the picture is more than 20 frames behind the newest). The GUI pass then
    uses the same picture. Measured (demo 48): 0.00 degrees and blocks off in every case; the cost is that the world moves
    when the picture does, 63 ms after ULTRAKILL's newest camera at 30 fps and 7 ms at about 240 fps (the arms, HUD and
    effects were always that late). The "Picture Sync" setting (on by default) switches back to the old way.
  - **Each picture is the frame its camera says (round 35b, the user: the blood still shifted with Picture Sync on, at 30 and
    60 fps).** The overlay camera that copies ULTRAKILL's frame and draws the HUD over it has a texture of its own, and Unity
    draws such cameras before the ones that draw to the screen, whatever their depth: so it copied `mainTex` and the stain
    plane before ULTRAKILL's main camera had drawn this frame, and each picture was the frame before's, sent with this frame's
    camera. Since round 35b the overlay is switched off and drawn by hand once the frame is done (`Layering.EndOfFrame`, from
    Arena's `WaitForEndOfFrame` coroutine). Found with demo 49 (`StainProbe`, below): the blood, and a flat grey square
    ULTRAKILL drew on the floor, lay exactly where the camera of the frame before put them (0.000 blocks off through it, 0.06
    to 0.2 through the picture's own); since, 0.000 through the picture's own. Pictures are also one ULTRAKILL frame fresher
    than before. (A camera probe, `{"t":"debug","what":"probecamera"}`, had shown the main camera drawing exactly from the
    reported camera; setting the stain decals' shader globals ourselves changed nothing.)
  - **The stain mask from this frame's depth (round 35b).** In 26.3 the GUI is gathered (`GameRenderer.extract`) before the
    world is drawn (`render`), so `StainMask.compose`, run as the picture's HUD element was gathered, used the frame before's
    depth copies: on a frame where the camera moved, the blood went by where mobs and plants had been. It now runs just before
    the GUI is drawn (`GameRendererMixin`, before `GuiRenderer.render`; `FrameOverlay.beforeGui`).
  - Minecraft copies the newest frame into a texture and draws it over the world, just above its own screen
    overlays (`FrameOverlay.java`). It uses its own pipeline: Minecraft's premultiplied GUI pipeline with the
    fragment shader `assets/ukpassthrough/shaders/core/ultrakill_picture.fsh`, because Minecraft's own
    shader drops every pixel with alpha 0 (ULTRAKILL's glows).
  - While V1 drives, Minecraft's hotbar, hearts, crosshair and other player HUD elements are hidden, and so
    are its pop-ups (advancements, tips; `ToastManagerMixin`), which at a big GUI scale cover the style
    meter. The Sandbox's "cheats enabled" notices are hidden too (`Patches.cs`).
- **Mobs and damage (stage 5):**
  - Minecraft sends every living thing within 48 blocks (not players or armor stands) 20 times a second:
    id, feet, box size, eye height and health (`MobStream`).
  - ULTRAKILL keeps one invisible stand-in per mob (`Mobs.cs`). It has an `EnemyIdentifier`, plus "Body"
    and "Head" box hitboxes on the Limb layer, each with its own kinematic body (the head is the top of
    the box, from just under the eyes). A depth-only box hides effects behind the mob.
  - Every ULTRAKILL weapon reaches enemies through `EnemyIdentifier.DeliverDamage`. A Harmony prefix sends
    a stand-in's hits to Minecraft instead (`Patches.cs`), using ULTRAKILL's damage formula (headshots
    add the crit multiplier) and its blood, which heals V1.
  - Minecraft hurts the real mob as the player's attack, ×10 (`MobHits`; a revolver headshot kills a
    zombie). Every hit lands (the hurt cooldown is reset: in 26.3 that's `LivingEntity.damageCooldownTime`; until round 34 the mod
    reset `Entity.invulnerableTime`, which 26.3 no longer uses for it, so a burst of equal hits such as shotgun pellets or nails only
    counted its first), and drops, experience and advancements work as usual. The server's half is `server.ServerHits` (round 34).
  - Minecraft then answers with the mob's health. ULTRAKILL gives the style points for the hit or kill at
    that moment (`StyleCalculator.HitCalculator`). A dead mob's stand-in stops taking hits.
  - Weapon mechanics:
    - **Explosions** only hurt an enemy with a collider on its `EnemyIdentifier`'s own object, so the
      stand-in has one: a trigger the mob's size, on the EnemyTrigger layer like a real enemy's.
    - **Coins** (and homing and auto-aim) pick enemies from ULTRAKILL's target tracker. A real enemy
      registers there through its `Enemy` component; a stand-in registers itself (`StandIn` is an
      `ITarget`).
    - **Knockback:** each hit's force goes to Minecraft and becomes a push on the mob (force ÷ 20000 blocks
      per tick, at most 1.5). A rocket throws a mob several blocks up.
    - **Fire:** each hitbox has a `Flammable`, as a real enemy's limbs, so explosions set a stand-in alight and the
      Firestarter's gasoline goes on it as fuel. ULTRAKILL's burning ticks and burning gasoline hit it with the
      hitter "fire"; Minecraft takes that as fire damage caused by the player (no knockback, nothing for mobs that
      don't burn) and sets the mob alight there too. A mob that burns in Minecraft (flag 1 in the mob list)
      lights the gasoline it stands in and catches if it's gasolined (`StandIn.Ignite`). Gasoline on a mob goes
      to Minecraft as `oil`, which tints the mob dark amber (`Oil`, `LivingEntityRendererMixin`).
    - **Gasoline on the ground:** ULTRAKILL multiplies it into the surface colour, as it does blood, so the
      plugin draws the gas decals over white into a texture of its own while any exist (that gives the
      multiplier: nearly black with a blue and purple edge) and sends it as the gasoline plane; Minecraft
      multiplies it into its frame behind mobs, like the blood.
    - **Whiplash:** the hook catches the stand-in's EnemyTrigger box. A patch after `HookArm.FixedUpdate`
      (`Mobs.Whiplash`) makes heavy mobs (width × width × height of 2 blocks or more) pull V1 to them, and
      sends the pull on a light one to Minecraft (`pull`), which moves the real mob towards V1's camera at the
      hook's speed (1.5 blocks a tick) until it's just short of V1. ULTRAKILL would only let go at 0.25 units,
      closer than Minecraft lets a mob come, so the plugin lets go once the mob is within 1 unit of V1, stuck, or
      pulled for 3 s.
    - **Fire spreading** (`Fires`, both sides): burning gasoline sets Minecraft's flammable blocks alight by its
      lava's rules (an empty spot beside or above something that burns, where the game rules let fire spread),
      and Minecraft's fire, lava and lit campfires near V1 light ULTRAKILL's gasoline.
  - **ULTRAKILL's enemies and Minecraft's mobs (round 18):**
    - ULTRAKILL side (`Infighting.cs`): a mob is chased through ULTRAKILL's own targeting: the stand-in's body is the
      enemy's `target` and its `fallbackTarget`, with `prioritizePlayerOverFallback` off, so `EnemyIdentifier.UpdateTarget`
      doesn't turn it to V1 meanwhile. Which mob depends on the player's game mode (round 19; Minecraft's `body` message
      carries `gm`): in survival the mob that hurt it last, until V1's weapon hits it (a `DeliverDamage` with a
      `sourceWeapon`, ULTRAKILL's own sign) or the mob is gone, else V1; in creative the nearest stand-in it sees (within 40
      blocks), with its `ignorePlayer` set so it never picks V1 (put back in survival). ULTRAKILL never lets husks hurt husks, and the stand-ins are Filth to it, so while an enemy's melee
      (`SwingCheck2.CheckEidCollision`) or shot (`Projectile.Collided`) meets a stand-in, the attacker's type is the
      Leviathan's for that moment (`Patches.cs`). Their hits go to Minecraft with which enemy it was (the swinging one,
      else the nearest going for that mob). Each enemy is shrunk to 80% when it first appears
      (`SandboxTools.FitToMinecraft`; not one the Alter tool resized).
    - Minecraft side (`UkEnemy.java`, `UkEnemies.java`): an invisible entity for each of ULTRAKILL's enemies (its own
      entity type, drawn by nothing, not saved, nothing to bump into, not under the crosshair, but hit by projectiles),
      at the enemy's place and the size of its hitboxes. It's an `Enemy`, so iron and snow golems go for it. Hostile mobs
      that hunt players get a target goal for it at the same priority (`HuntGoal`), and every half second one that's
      after V1 turns to one of ULTRAKILL's enemies 3 blocks nearer, or back. A hit from one of ULTRAKILL's enemies is a
      mob attack from its entity (Minecraft's knockback, and the mob fights back). What hurts the entity goes to
      ULTRAKILL as damage on the enemy (÷10, as V1's hits are ×10), dealt as from another enemy.
  - **Launches shown at once (round 18, `Launches.java`):** Minecraft sends a mob's place every 3 ticks and the client
    plays the ticks it missed over the next 3, so a launched mob showed going up about 210 ms after ULTRAKILL's shockwave
    reached it. For 2 s after a launch the server sends that mob's place every tick (`needsSync`), and the client works
    the flight out as the server moves it (its gravity and air drag, from where the mob is seen) and shows it from the
    moment the message arrives (both of the places Minecraft draws an entity between are set), then waits at its top for
    the server's places to catch up and follows them. Measured: about 15 ms.
  - **Respawning:** a patch on `StatsManager.Restart` after V1 died asks Minecraft to move Steve to his respawn
    point (`ServerPlayer.findRespawnPositionAndUseSpawnBlock`, then `teleport`; `Respawn.java`), and V1 is put
    there once the ground has arrived, as when it first arrives.
  - **Blood stains:**
    - Hidden blocks are drawn with ULTRAKILL's `Master` shader, its per-target blending set so only depth
      and normals are written, and tagged "Floor": stains need both.
    - ULTRAKILL tints the surface colour under its stains, and a hidden block has none, so the plugin draws
      the stain decals again into a texture of their own (`Layering.DrawStains`), which goes to Minecraft as
      the stain plane. Not into the picture: the HUD's soft edges drawn over a stain there blended with it,
      and Minecraft showed a red outline round the HUD.
    - Minecraft's shader multiplies dark red into its own frame there (a draw with a multiply blend, before
      the picture goes on top), so the blood is lit like the block it lies on: dark at night, dark red on
      stone, darker red on netherrack.
    - Mobs in front: ULTRAKILL knows a mob only as a box, so mobs' boxes draw after the stains (and clear
      the colour of solid things behind them first, `Mobs.DrawErase`), and Minecraft hides the stains behind
      the mob's real shape. While V1 drives, Minecraft draws the solid terrain in a pass of its own just
      before its main pass (which then leaves the terrain out), copies the depth, and copies it again after
      the main pass (`StainMask`, `LevelRendererMixin`). Where the two copies differ, something stands in front of the ground, and the
      shader leaves the stain out.
  - The player's damage, after Minecraft's own checks (creative, difficulty, shields, the hurt cooldown),
    is cancelled before Steve's health changes and sent to V1 ×5 (`PlayerMixin`). V1 takes it with its
    usual hurt flash and brief invincibility. Falling, drowning, starving, the void and suffocation are
    dropped: V1 doesn't take those in ULTRAKILL. Since round 35b the player can't drown at all while V1 drives
    (`LivingEntityMixin`: `canBreatheUnderwater`, on both sides): its air doesn't run down, so there's no drowning
    hurt and no drowning sound (which had still played, the user's report), and no bubbles.
  - **Parries:** Minecraft sends the arrows (not stuck in a block) and fireballs (ghasts', blazes', wither
    skulls, breeze wind charges) near the player, except the player's own (`Projectiles`). ULTRAKILL keeps a
    bare object with a `ParryReceiver` for each, without a collider, so none of its physics sees it
    (`Shots`). A patch on the punch (`Punch.ActiveFrame`) finds the nearest one within ULTRAKILL's own reach
    (a 3-unit sphere 3 units ahead, or 1.5 units from the camera), with positions guessed 0.05 s ahead so the
    parry reaches Minecraft in time. A little more generous than ULTRAKILL's own, for the delay between the
    games: a projectile that would reach V1 within 0.12 s is in reach too (fast arrows come into reach
    sooner), and one that hit V1 up to 0.15 s ago can still be parried (the parry's full heal undoes the
    hit, and a copy flies back). It hands that one to the punch's own parry code: hook animation, flash
    and hitstop, full health and stamina, "PARRY". Minecraft then turns the projectile along V1's aim (at
    the mob under the crosshair, auto-aim included), twice as fast (2.5 to 5 blocks a tick), owned by the
    player, with a critical arrow's trail. A ghast's fireball goes back as when Steve hits it. If it hit
    the player in the moment before the parry arrived, V1 doesn't take that damage and a copy flies back
    from the player's eyes.
  - **Lighting:** Minecraft works out the colour its own lightmap gives the block and sky light at V1's
    camera, with the same inputs and formula as `lightmap.fsh` (time of day, the Nether's ambient light, the
    brightness option, night vision, darkness), and sends it (`V1Light`). ULTRAKILL multiplies the Sandbox's
    remaining lights (its outdoor lights) and the ambient colour by it, as its own time-of-day changes scale
    them (`SceneLight`), so V1's arms and gun (and coins, rockets) darken with it, and so does V1's own lamp (a dim
    point light on V1). Glowing parts, effects and the HUD stay bright. Everything goes back when V1 mode is off.
  - **Light on ULTRAKILL's enemies** (round 22, `EnemyLight.cs`): ULTRAKILL draws its enemies from their own colour
    whatever the light, so the scene's lights don't reach them. Each enemy (alive or dead), Sandbox prop and piece of
    gore near V1 asks Minecraft for the light where it is (`lightat`, at about a mob's eye height; Minecraft takes the
    brightest of that block and the ones above and below it), and its material colour is multiplied by it in the
    renderer's property block, beside ULTRAKILL's own values there. Only lit shaders (ULTRAKILL/Master, psx/vertexlit,
    Standard); glows and effects stay bright. `{"t":"debug","what":"enemylight","survey":1}` lists what each enemy in the
    spawn menu's list takes it on.
  - **Dimension changes:** Minecraft drops V1's last pose the moment it gets a new level (portal, `/tp` to
    another dimension), and ignores camera messages from before, so Steve isn't pulled back to V1's old
    coordinates; ULTRAKILL then places V1 where Steve arrived.
  - **Water and lava** (`Liquids.cs`): the water blocks of each section are merged into as few boxes as
    possible (only blocks with the same surface height merge, and only full-height ones upwards), as trigger
    boxes on ULTRAKILL's Water layer. All water is one ULTRAKILL `Water` (and all lava another): with one per
    section, V1 between two would float twice as hard and splash at every border. Each section's boxes sit on
    a child object of their own (thousands on one object made adding them take up to 17 ms), whose
    `WaterPart` passes the trigger messages on to the Water; the Water's own list of colliders is the boxes
    within one section of V1. ULTRAKILL's code does the rest. Lava is a Water that wets nothing, without
    water's splashes and bubbles. A patch on `GroundCheck.BounceOnWater` stops the skim at the seams between
    boxes (a sliding V1 sinking from one box into the next isn't landing on water).
  - **Blocks V1 is in:** while V1 drives, the player has no physics, and Minecraft skips the blocks such an
    entity is inside (as for spectators). `EntityMixin` makes them count for the player again, so portals,
    lava, fire, cactus, magma, pressure plates and tripwires notice V1 (and their damage goes to V1).
  - **Teleports in the same world** (`Teleports.java`, `ClientPacketListenerMixin`): when the server puts the
    player somewhere else (an end gateway, `/tp`, an ender pearl), Minecraft tells ULTRAKILL (`moved`), which
    holds V1 until the ground there is built and puts it down. Camera messages from before don't count, or
    they'd pull Steve back.
  - **Third person** (`ThirdPerson.cs`): just before ULTRAKILL renders, its main camera goes over V1's right shoulder,
    looking along V1's aim (its line of sight crosses the aim 10 blocks out), or in front of V1, looking back; stopped
    short of blocks (in at once, back out over a moment). It comes back once the HUD camera has drawn, so aim, shots
    and sound never move. It's placed from where the camera rests in V1's head (`CameraController.GetDefaultPos`:
    no walking bob, 35% of the screen shake), so nothing but V1's own movement moves the picture. ULTRAKILL's
    crosshair is moved to where V1's aim lands as this camera sees it. When V1 climbs a step, ULTRAKILL lifts it at
    once and lets its camera glide up after it; a patch on `ClimbStep.HandleCollision` notices, and V1's body is drawn
    gliding along with the camera. None of the Sandbox's lights reach the body's layer (only the level's baked light
    probes), so its materials' `_Color` gets Minecraft's light (a `MaterialPropertyBlock`); the wings' glow is apart
    from it and stays bright. It doesn't ask for ULTRAKILL's singletons
    unless V1 plays: asked in the menu, they stay empty for objects that wake up before V1 (that cost the camera its
    link to V1's movement, and mouse look). For that time the main camera also
    sees the Portal layer, where ULTRAKILL keeps V1's own body (the one it shows in portals, animated by
    `PlayerAnimations`), and the first-person arms and guns are switched off. Minecraft keeps its perspective key
    (wherever it's bound), tells ULTRAKILL the perspective (`persp`), and renders from the camera ULTRAKILL sends.
  - **Explosions** (`Explosions.cs`, `Explosions.java`): a patch on `Explosion.Start` reports each ULTRAKILL explosion
    that isn't harmless (damage or not: a rocket that hits a wall makes one without damage, and that's the one that
    should blow the hole), once a frame, the spheres at one spot merged into the biggest. Minecraft builds a
    `ServerExplosion` with the radius in blocks as its power, the TNT rules' block interaction and an
    `ExplosionDamageCalculator` that spares living things (ULTRAKILL's explosion already hit V1 and the mobs'
    stand-ins), and runs it without the explosion packet, so ULTRAKILL's fireball and bang are the only ones. The
    broken blocks reach ULTRAKILL as any block change does. A mixin at the end of `handleExplosion` sends a
    Minecraft explosion's push on the player to V1.
  - **Minecraft's rules** (`PlayerRules.cs`, `PlayerRules.java`, `BlockTraits.java`): patches around
    `NewMovement.FixedUpdate` give V1's ground a `CustomGroundProperties` (ULTRAKILL's own setting for a level's floor:
    grip, speed, jump) from the block under it, bounce it off slime, cap its speed in cobwebs and the like, climb
    ladders, push it in bubble columns, and apply the player's effects to its walk speed, jump power and gravity. On
    the Minecraft side the player's damage goes through armor, Resistance and absorption first, its healing and
    knockback go to V1, and a patch on `NewMovement.GetHurt` lets a totem in Steve's hand save V1.
  - The Sandbox's respawn checkpoint follows V1 while it stands on the ground, so after a death V1 comes
    back nearby. Its children stay where they are when it moves (`Arena.PlaceCheckpoint`, round 35c): one of them, "Fake
    Room(Clone)", has a gore zone, and a nailgun magnet (`Harpoon`) that sticks in a wall hangs from the nearest gore zone, so
    before any enemy had bled one would follow V1 about (the user's report: "sometimes when the player shoots a nailgun magnet it
    would teleport to them"). ULTRAKILL reads its restart key (R) through Unity's old input manager, which the
    forwarded keys don't reach, so the plugin restarts on a forwarded R itself.
- **ULTRAKILL's window:** fullscreen ULTRAKILL minimizes itself when it loses focus, and a minimized game
  stops rendering. So while V1 plays, the plugin keeps it in a window behind Minecraft's, with Minecraft's
  shape (the field of view only matches at the same aspect). Its size is Minecraft's divided by a whole
  number until it's at most `MaxRenderHeight` (1080) tall, so the picture scales up evenly. ULTRAKILL
  applies its own saved screen setting at every start, so normal play isn't affected.
- **The Sandbox:** the plugin switches off every root object that holds level geometry, keeping the player,
  the HUD, the game controller, the stats manager, the respawn checkpoint and the lighting
  (`SandboxLevel.cs`). V1 is held still until the ground under Steve's spot has arrived, then placed
  there. If it falls out of the world, it goes back to Steve.

## Building

`tools\build.ps1` builds both halves and installs them (`-Only mc`, `-Only uk`, `-NoInstall`). It falls
back to the Gradle-cache build below by itself while maven.fabricmc.net is unreachable. Close ULTRAKILL
first, because it locks the plugin DLL. The pieces:

- **ULTRAKILL plugin:** `dotnet build uk\UKPassthrough.csproj -c Release`. It compiles against your
  installed ULTRAKILL (`-p:UltrakillDir=...`) and the profile's BepInEx (`-p:BepInExDir=...`); nothing from
  them is copied into this folder. Copy `uk\bin\Release\UKPassthrough.dll` to the profile's
  `BepInEx\plugins\UKPassthrough\`.
- **Minecraft mod:** `cd mc` then `gradlew build` (JDK 25). The jar is `mc\build\libs\ukpassthrough-0.2.0.jar`.
  - While maven.fabricmc.net is unreachable, build from the Gradle cache and the Fabric API jar in
    `mc\libs\fabric-api\` (from Modrinth):
    `gradlew build -Ploom_version=1.17.20 -Ploader_version=0.19.3 -PlocalFabricApi`
    That folder isn't in the repository: put `fabric-api-0.161.0+26.3.jar` there and unpack the jars in its
    `META-INF\jars\` into `mc\libs\fabric-api\nested\`.
  - `gradlew runClient` (same flags) starts a dev client that opens a test world called `ukdev` by itself.
    With the environment variable `UKPASSTHROUGH_DEMO=1` it also puts Steve on the surface at a fixed spot
    and, once V1 drives, plays a short input script (walk, turn, jump, dash). It logs V1's position after
    each step, so the input path can be checked with nobody at the keyboard. Then it builds a stone box
    ahead, throws a coin, fires four shots, and logs the frame rate and the picture's cost. Then it
    summons a husk that doesn't move, shoots it with the revolver, and hurts the player by 4. Last, a
    husk that can't be hurt (Resistance V) takes a rocket, and its height is logged, for knockback
    (`DevDemo.java`).
  - `UKPASSTHROUGH_DEMO=2` checks stains and parries instead: a flat stone floor, 25 stains on it with a
    husk among them (for screenshots), then two arrows punched when 4 and 3 blocks away, one not punched,
    and a ghast's fireball punched. Each parry is logged ("parry: minecraft:arrow ... sent back").
  - `UKPASSTHROUGH_DEMO=3` checks lighting, late and early parries and the Nether: midnight outside, a closed
    stone box, noon (the light colour is logged each time, for screenshots of the gun), an arrow punched only
    after it hit and a fast arrow punched 6 blocks away, then a sealed netherrack room in the Nether with a
    husk shot three times (real blood) and 25 stains.
  - `UKPASSTHROUGH_DEMO=4` checks the HUD over blood and Minecraft's own view movement: a stone floor with
    stains ahead, left and right, V1 looking at them (for screenshots: no red outline round the HUD), then V1
    hurt every 12 ticks for 6 s, then 5 s of nausea (for a recording: the world mustn't tilt or wobble).
  - `UKPASSTHROUGH_DEMO=5` checks the Firestarter, fire and the Whiplash: noon, a stone floor sprayed with
    gasoline (with a render probe), a 100-health husk sprayed and then lit by a rocket (its health is logged as it
    burns), a husk that can't walk whipped in from 10 blocks, an iron golem whipped (V1 goes to it), and a husk
    set alight with a command in a fresh puddle (Minecraft's fire lights ULTRAKILL's gasoline).
  - `UKPASSTHROUGH_DEMO=6` checks letting go after the Whiplash (two husks whipped in from 10 blocks), fire
    spreading (a wooden floor and wall sprayed and lit; wood and fire blocks are counted), lava lighting a fresh
    puddle, and respawning (world spawn 30 blocks away, V1 killed, R).
  - `UKPASSTHROUGH_DEMO=7` checks water, lava, teleports and portals (on Peaceful): V1 walks into a 6-deep
    pool (its fall speed is logged), is moved 20 blocks with `/tp`, walks into lava, is moved into the pool
    (the fire goes out), stands in a Nether portal (to the Nether), steps out and back in (back again), walks
    into an end portal (the End), walks into an end gateway there, takes the End's way out (the script closes
    the credits), and slides off a step onto the pool (it should skim across).
  - `UKPASSTHROUGH_DEMO=9` checks third person: the perspective key bound to V for the run and pressed through
    Minecraft's keyboard handler; behind V1 while it walks, jumps, slides, dashes, shoots, takes out the rocket
    launcher and punches, then in front, then behind with a wall close behind (the camera stops at it), then first
    person; the camera's distance from V1's eyes is logged each time.
  - `UKPASSTHROUGH_DEMO=15` checks the inventory and V1's hand (in survival, then creative): Tab opens the inventory,
    dirt is dragged up, onto glass (they swap) and back, a click puts it in V1's hand, F places one and G lets go; then a
    sword (two hits on a husk), a pickaxe (F held at stone), glass from the rows above the hotbar, a grass block and the
    last one of its stack, a bucket at a pool, a golden apple, and an item from a creative tab. Minecraft's own F2
    screenshots along the way (`mc\run\screenshots`, named by the "demo shot" lines in the log).
  - `UKPASSTHROUGH_DEMO=16` checks blood and turning with something in V1's hand: blood stains ahead, V1 looking down at
    them with dirt, a sword and a torch in its hand (screenshots: no blood on any), then a turn through south with the
    sword ("sway at most ... degrees" in the log; a few is right, hundreds is the item swinging round).
  - `UKPASSTHROUGH_DEMO=18` checks mobs' reach, launches and parries: a husk hitting V1 standing still and moving side to
    side ("melee hit from ...: V1 n blocks past its box" and "missed" lines), a rocket into the floor beside a husk that
    can't walk and a ground slam 3 blocks from one ("the husk went up"), then a husk whose windups are parried with F,
    let land, and dashed away from.
  - `UKPASSTHROUGH_DEMO=20` checks the Sandbox arm (key 6): its spawn menu opened with a right click, its buttons asked of
    ULTRAKILL (`{"t":"debug","what":"menu"}`, answered by `debugmenu`), Minecraft's cursor moved onto one and clicked: Destroy
    on a dirt block and a husk, Move carrying and throwing a husk, an ULTRAKILL enemy placed (and whether it's on the navmesh:
    "enemies probe" in ULTRAKILL's log), a block built, Alter on it and Esc.
  - `UKPASSTHROUGH_DEMO=21` checks round 18: four ground slams beside a husk, two the old way and two shown at once ("launch
    timing" and "launch arc" lines: when the husk is first drawn higher, and its height every 25 ms), ULTRAKILL's enemies'
    sizes (`{"t":"debug","what":"sizes"}`, "sizes probe" in ULTRAKILL's log), and fights: a Filth and two zombies, a Stray and
    a skeleton, a Filth and a cow, a Filth and an iron golem, a Schism and a zombie that V1 shoots ("fight" lines). It
    places ULTRAKILL's enemies with `{"t":"debug","what":"spawn"}` and clears them with `clearenemies`.
  - `UKPASSTHROUGH_DEMO=24` checks round 21: a husk's windups parried by F with a diamond sword, then a stick, in V1's hand
    ("parry: V1's swing during mob n's windup" in ULTRAKILL's log, "V1 parried mob n" in Minecraft's).
  - `UKPASSTHROUGH_DEMO=23` checks round 20: eight kinds of projectile fired at V1 and punched ("parry: ... sent back"), a bow
    in V1's hand shot and its arrow boosted with F ("projectile boost", "PROJECTILE BOOST" in ULTRAKILL's log), and an ender
    pearl thrown up and punched away on its way down (where Steve ends up).
  - `UKPASSTHROUGH_DEMO=22` checks round 19, whom ULTRAKILL's enemies go for by game mode (`{"t":"debug","what":"targets"}`,
    "targets probe" in ULTRAKILL's log): in survival a Schism, a zombie that hits it, V1's revolver shot at it, the zombie
    killed; in creative another Schism, shot, then a zombie; then survival again.
  - `UKPASSTHROUGH_DEMO=19` checks parries on the mobs with attacks of their own (round 16b): an iron golem, a hoglin, a
    zoglin, a bee, a big slime, a big magma cube and a screaming goat, one after the other, each parried at its first
    windup ("V1 parried mob ..."), with an F2 screenshot of the flash on each.
  - `UKPASSTHROUGH_DEMO=17` checks V1 in the inventory and Minecraft's weapons: the inventory with the mouse in the middle
    of the player's box, then left, right, above and below it (V1 turned towards it), at midnight in third person and in
    the creative inventory's tab; then V1 hurt, a sword's hits and kill on a husk, a sweep over two husks, an axe, a mace,
    a spear (from 3 blocks: a spear can't reach closer than 2) and a pickaxe each killing a husk, and the sword killing an
    iron golem. ULTRAKILL's log has a "strike:" line for each hit (style given) and "v1 probe:" lines (V1's health, style).
  - `UKPASSTHROUGH_DEMO=12` checks Minecraft's rules on V1: on a field with lanes of stone, packed ice, soul sand and
    honey, slime, a cobweb tower, a ladder and a bubble column, how far V1 walks and slides, how high it jumps, falls,
    climbs and rises ("track" lines in Minecraft's log); then Speed II, Jump Boost II, Levitation, Slow Falling,
    damage with and without Resistance II and a diamond chestplate, Regeneration, Instant Health, Poison, Strength II
    on a husk, a husk's knockback, and a killing blow with a totem in the offhand.
  - `UKPASSTHROUGH_DEMO=11` checks explosions: a wall 8 blocks ahead (2 thick, 7 wide, 5 high) rebuilt between shots,
    of dirt, stone, obsidian, dirt with a TNT block and oak planks, each hit by a rocket (what's left is counted), V1
    walking through the dirt hole, a core from the shotgun, and a creeper going off 4.5 blocks ahead on Normal (it
    should hurt and push V1). ULTRAKILL's log says how long each hole took to be collision again.
  - `UKPASSTHROUGH_DEMO=10` checks how third person holds still and how V1's body is lit: a stone field with pillars,
    V1 over the shoulder walking, panning, strafing, walking while panning and walking over a step, each with a
    per-frame record from ULTRAKILL (`{"t":"debug","what":"view"}`, `ViewTrace.cs`: how far V1's body moves on the
    picture and the camera turns against V1's look from frame to frame, written to `BepInEx\ukpassthrough-view-*.csv`
    with a summary in the log); then noon, midnight and a closed stone box in third and first person, with
    `{"t":"debug","what":"body"}` (`RenderProbe.Body`: V1's materials, the lights and the layers they reach, and the
    mean brightness of V1's body or arms in ULTRAKILL's picture).
  - `UKPASSTHROUGH_DEMO=8` puts V1 into the nearest deep ocean: it sinks to the bottom and walks along it for
    10 s; ULTRAKILL's log says how many water boxes there are and what building them cost.
  - `UKPASSTHROUGH_MASK_DEBUG=1` shows the stain mask instead of ULTRAKILL's picture: magenta where
    something stands in front of the terrain.
  - `UKPASSTHROUGH_DEMO=46` checks online multiplayer (round 34), the host's side (`DevMultiplayer.java`): it opens the dev world to
    LAN on port 25570 (signing in switched off for the test's offline guest) and waits up to 4 minutes for a second Minecraft to join:
    `tools\start_installed.py --guest` (the launcher installation's files as "Guest", in `game\minecraft-guest`, its link on port
    25601) with `tools\fake_guest.py` as its ULTRAKILL. Then: the guest put 5 blocks east of V1, screenshots of its V1 as ULTRAKILL
    draws it (first person and third), V1's revolver at the guest while the guest's fake ULTRAKILL shoots back, both put back, a husk
    beside the guest (its windups and hits go to the guest; the guest's shots kill it), and "M0" to "M6" lines with what the server has
    of each player's V1. `fake_guest.py` also explodes a rocket and swings the Jackhammer beside it, sends an impact frame, dies, comes
    back and keeps one of ULTRAKILL's enemies for 5 s, and ends with a summary ("PASS": V1 was hurt, the host's V1 seen, every hit
    answered). With `UKPASSTHROUGH_DEMO=47` the guest takes its own F2 screenshots and logs whether the host's player is drawn.
    Start the guest's java with PowerShell's `Start-Process` (`start_installed.py --guest --print` writes its arguments to a file):
    started from Git Bash or Python the second Minecraft has crashed while loading, and through WMI it gets no desktop to draw on.
    Round 35 added a second part (the host's "M7" to "M10"): the pvp rule off, the guest 8 blocks east, a Filth 2 blocks from V1
    (the host's targets probe every 2 s), then the host aims at the guest's own enemy and shoots it five times. `fake_guest.py`
    waits for the host's enemy in its mob list (flag 16) and the `ghosts` look, shoots it lightly (it turns to the guest), keeps an
    enemy of its own made from that look 3 blocks south (dies after two of the host's hits: `ukkilled` and a dead look), and kills
    the host's enemy (`ghostkill` back); its "PASS" needs those too. The guest's fake ULTRAKILL draws no picture, so the guest's
    Minecraft draws the host as Steve (round 35's rule).
  - `UKPASSTHROUGH_DEMO=48` (round 35, `DevSync.java`): ULTRAKILL held to 30 fps (`{"t":"debug","what":"fps","cap":30}`, `cap` 0 puts
    its own back), a still Filth and a husk's blood ahead, then turns and strafes the old way and the new (`FrameOverlay.syncCamera`),
    and again at ULTRAKILL's own frame rate; each part logs `FrameOverlay.takeSlip` (how far the world's camera was from the shown
    picture's, and how much older it was than ULTRAKILL's newest), with F2 shots S1 to S4.
  - `UKPASSTHROUGH_DEMO=49` (round 35b, `DevSync.run49`, `StainProbe.java`): what's on screen, not just the cameras. Each new picture's
    stain plane is traced, pixel by pixel, through the camera the world was drawn from onto the flat floor into 0.1-block cells;
    standing still that's the blood as it lies (the reference), and moving, the offset that best matches the reference is how far
    the blood is shown off it. The same picture is traced through the cameras of the frames 2 and 1 before and 1 after too: the one
    that gives 0 is the camera it was really drawn with. Parts: R the reference, A to G the old and new ways at 30 and 60 fps
    turning and strafing back and forth and standing still, H to J a flat grey square in ULTRAKILL's picture
    (`{"t":"debug","what":"marker","flat":true}`) measured the same way, K that with the overlay drawn as before
    (`{"t":"debug","what":"overlayatend","on":0}`), then V1 30 s in a pool 5 deep (its air every 5 s). Lines start "demo 48+".
  - `UKPASSTHROUGH_DEMO=50` (round 35c, `DevSync.run50`): the Attractor nailgun's magnets into a stone wall before anything has bled,
    one with the checkpoint's rooms moved along with it as before (`{"t":"debug","what":"checkpointrooms","on":0}`) while V1 strafes,
    one with them kept in place; `{"t":"debug","what":"magnets"}` logs each magnet (place, what holds it, the gore zones) every
    second in ULTRAKILL's log. Measured: the old way the magnet kept 8.3 units from V1 as it went (z 207.6, 201.5, 193.2, 185.0);
    the new way both magnets stayed put (V1 8.4 then 23.5 units away).
  - `UKPASSTHROUGH_DEMO=51` (round 35c, `DevMultiplayer.shots`), with `fake_guest.py --shots` and the guest as for demo 46: the host
    faces a stone wall 12 east, the guest 6 south, and fires the revolver, the Attractor (sawblades, then a magnet), a rocket into
    the floor, the pump shotgun (slot 2's second: its first on this PC is the Jackhammer) and the railcannon. The fake guest counts
    the `fx` that reach it and sends each batch back 1.5 s later 3 blocks south as its own, so the host's F2 shots S1 to S5 show the
    copies alone; `{"t":"debug","what":"sharedshots"}` logs the counts (records by kind and why: new, full, drift, turn, size,
    brief), with `"trace":1` each correction's reason. "PASS" needs projectiles, ends, beams and explosions.
  - `UKPASSTHROUGH_DEMO=52` (round 36, `DevMultiplayer.round36`), with `fake_guest.py --r36` and the guest started with
    `UKPASSTHROUGH_DEMO=53` (it turns its PvP on): the host's revolver at the guest with its own PvP off, then on, and the guest's
    hits on the host each time; a coin with Coins Hit Players on and off (the guest 5 blocks off, a still zombie 9); a Filth by the
    guest, F7 to Steve (screenshots S1 first person, S2 third, Steve's head turned 90 degrees, `FrameOverlay.takeSteveStats`), F7
    back; V1 killed (`damage ... generic`) and R three times: the old way (`restartreload` on, `ServerUkEnemies.handovers` off, the
    world spawn 200 east), the world spawn by the guest, 200 east; then the guest sent 200 east. "enemies on the server" lines say
    who owns which enemy at each step; the fake guest takes the enemy it's handed (as its enemy 900, at half the health) and lets it
    go on `release`. "PASS" needs all six hits answered and an enemy handed there and away.
  - `UKPASSTHROUGH_DEMO=54` (round 37, `DevMultiplayer.round37`), with `fake_guest.py --r37` and the guest started with
    `UKPASSTHROUGH_DEMO=55`, or alone with `UKPASSTHROUGH_SOLO=1` (no guest; part F then finds no enemy of the guest's): this player
    as Steve with a diamond sword. A: a Filth bites him, then `{"t":"debug","what":"steveautoparry","on":1}` clicks whenever
    something parryable is within reach; B: the sword (`gameMode.attack`) on a still Filth; C: a Stray's shot parried (with an
    `enemyground` trace); D: a still Filth behind his hand and sword, shots S5a (hand mask off, `FrameOverlay.handMask`) and S5b (on);
    E: 2 s of walking (`SteveCamera.takeStats`, `{"t":"debug","what":"stevesounds"}` counts V1's skipped footsteps and landings);
    S6 third person with the guest's V1 behind him; F: the fake guest's enemy 901 hits him and his sword hits it. "PASS" needs its
    hits answered and the sword's `ukhurt` on 901.
  - `UKPASSTHROUGH_DEMO=56` (round 38, `DevMultiplayer.round38`, alone): this player as Steve with resistance V. S: a left click
    looking at the floor ("steve's parry: the punch is out … a floor or wall: … ahead"); H: a Stray and a Filth, Steve's fist (a click and
    a hit) on the nearer every 2 s, 8 times, with `{"t":"debug","what":"enemyground","for":75,"every":0.5}` (each enemy's place, body,
    agent, falling, knockback, grounded and speed); K: three Filths and three Strays killed with the sword ("steve's kill"). The kill push
    is `{"t":"debug","what":"stevekill","push":share}`.
- **Launcher installation:** `tools\setup_minecraft.py --loader <version> --mods <jars>` (the launcher must be
  closed). It does what the Fabric installer does, with every library checked against its SHA-1.

## Test tools

`tools\.venv\Scripts\python tools\fake_uk.py` pretends to be the ULTRAKILL plugin, to test the Minecraft mod
alone. `tools\fake_mc.py` pretends to be the Minecraft mod, to test the plugin alone. Both print a summary
and exit 0 when the other side said hello and answered pings.

- `fake_mc.py --terrain` also opens a world and sends a small known scene:
  - flat ground, with the player at (0.5, 64, 0.5) facing east;
  - a 5-block pillar at x 8;
  - a wall at z 8 with a 2-high doorway;
  - a slab step and a fence post;
  - a block at (4, 64, 0) that comes and goes every 4 seconds.

  With it you can check positions, mirroring and live updates in ULTRAKILL without Minecraft.
- More `fake_mc.py` options:
  - `--drive`: walks V1, switches V1 mode off and on, walks again, and fails if V1 didn't move. Start
    ULTRAKILL after it (`tools\start-ultrakill.bat`); ULTRAKILL then opens in the background, which this
    check needs.
  - `--view WxH`: pretends Minecraft's window has that size.
  - `--fire SECONDS`: fires the revolver every 0.6 s.
  - `--marker X,Y,Z,SIZE`: a grey test cube. `16.5,66,4.5,4` sits behind the pillar, which should cut a
    see-through strip out of it in the picture.
  - `--probe`: writes what draws ULTRAKILL's picture (cameras, canvases, shaders) and raw frames to the
    profile's `BepInEx` folder. `tools\frame_png.py` turns those frames into PNGs.
  - `--mob X,Y,Z[,HP]`: a zombie-sized mob. Hits on it are applied (×10) and answered like the mod does.
    `6.5,64,0.5` stands in front of the spawn with its head at eye level.
  - `--hurt N` hurts V1 by N, and `--press-r S` presses R S seconds later (the restart after a death).
  - `--light R,G,B`: says Minecraft's light where V1 is has this colour (0.1,0.1,0.1 is a dark cave).
  - `--shot DIST,SPEED[,PUNCH]`: an arrow DIST blocks ahead of V1's camera flies at it at SPEED blocks a tick
    (0 hovers), and F (the punch) is pressed PUNCH seconds later. The summary says "arrow parried" or
    "arrow hit".
  - `--mechanics` (with `--mob`) runs a sequence:
    - 25 stains on the ground ahead, plus a render probe;
    - three revolver shots and 2 s of slot 3;
    - a coin, thrown and shot by the plugin (the `coin` test command, no aiming needed);
    - a rocket from slot 5.
- `tools\uk_frame.py --raw` also saves each frame's colour and alpha separately. The stain plane is saved as
  `uk-NN-stain.png` (white where blood is) whenever it has any, and the gasoline plane as `uk-NN-oil.png`.
- The plugin's test commands (`{"t":"debug","what":...}`): `render` (the render probe; it also captures the
  gasoline decals and ULTRAKILL's blood and gasoline blending over white and grey), `marker`, `coin`, `stains`,
  `weapon` (`"slot":5,"variation":2` holds the Firestarter), `input` (what ULTRAKILL's camera makes of the forwarded
  mouse), `view` (`"label":"a","s":5`: a per-frame record of the third-person camera) and `body` (`"label":"a"`: how
  V1 is lit, with its picture saved as raw RGBA for `tools\frame_png.py`).
- `tools\uk_frame.py` reads the picture from the shared memory the way the mod does, prints the frame rate
  and saves frames as PNGs (to `game\frames`).
- The plugin's config (`BepInEx\config\dev.ukmc.ukpassthrough.cfg` in the profile) has `DumpScene`, which
  writes the Sandbox's object tree to a file, `ShowBlocks`, and `MaxRenderHeight` (the tallest picture
  ULTRAKILL renders for Minecraft; lower is faster).

## Credits

- Built from the structure of `examples/minecraft-gta5-passthrough` in
  [universal-modder](https://github.com/rehan-remade/universal-modder) (MIT), with the roles reversed.
- [Fabric](https://fabricmc.net) (Loader, API, Loom), [BepInEx](https://github.com/BepInEx/BepInEx),
  [Java-WebSocket](https://github.com/TooTallNate/Java-WebSocket) (bundled in the mod).
- Written with Claude Code.
- Minecraft belongs to Mojang Studios and Microsoft, and ULTRAKILL to Arsi "Hakita" Patala and New Blood
  Interactive. This is a fan project. No game files or decompiled code are part of it.
