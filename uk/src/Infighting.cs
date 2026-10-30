using System.Collections.Generic;
using Newtonsoft.Json.Linq;
using UnityEngine;

namespace UKPassthrough
{
    /// <summary>
    /// ULTRAKILL's own enemies (spawned with the Sandbox arm) and Minecraft's mobs fight each other (round 18, both ways, every
    /// mob). Whom an enemy goes for depends on the player's game mode in Minecraft (round 19, the user's choices):
    /// <list type="bullet">
    /// <item>Survival (and adventure): V1, as in ULTRAKILL, until a Minecraft mob hurts it; then that mob, until the mob is dead or
    /// far off, or V1 hurts it (a hit from a weapon: ULTRAKILL's own sign of V1's attack). Whoever hit it last.</item>
    /// <item>Creative (and spectator): the nearest of Minecraft's mobs it can see (a mob that hurt it first, for a moment), and
    /// never V1, as Minecraft's mobs leave a creative player alone: with no mob about it waits, and V1's hits don't change
    /// that. It ignores V1 as ULTRAKILL's own Ignore Player option does (its own setting comes back in survival).</item>
    /// <item>A mob is chased through ULTRAKILL's own targeting: its stand-in is the enemy's target and its "fallback target",
    /// which keeps ULTRAKILL from turning it to V1 meanwhile.</item>
    /// <item>Their hits reach the stand-ins as ULTRAKILL's enemies hit each other (hitter "enemy"; see <see cref="Patches"/> for the
    /// stand-ins being Filth to them), and go to Minecraft with which enemy it was (<see cref="AttackerOf"/>): there it's that enemy's
    /// attack, so the mob fights back.</item>
    /// <item>Minecraft has an invisible entity for each of these enemies at its place and size ({"t":"ukenemies","e":[id, x, y, z,
    /// width, height, ...]}, feet in blocks, 20 a second), which its mobs target and hit; those hurts come back as {"t":"ukhurt"}
    /// (<see cref="OnHurt"/>) and are damage on the enemy here, as from another enemy.</item>
    /// <item>Round 35 (online multiplayer): the entities are there whatever the setting (with it off Minecraft's mobs leave them
    /// alone), for the other players: their ULTRAKILLs draw these enemies (<see cref="Ghosts"/>) and their V1s' hits on them come
    /// back as "ukhurt" with "player". Whom an enemy goes for counts the other players' V1s too (<see cref="Decide"/>), and its
    /// attacks on one hurt that player's V1 by what they'd do to V1 here (<see cref="AttackOnV1"/>).</item>
    /// <item>Round 36: one another player's V1 is fighting stays awake when this V1 goes far (<see cref="OnWatched"/>), and goes to that
    /// player's ULTRAKILL when this V1 is too far to keep it (<see cref="OnRelease"/>); one comes here the same way (<see cref="OnAdopt"/>).
    /// While Steve has the controls (<see cref="Steve"/>) V1 isn't gone for.</item>
    /// <item>With the "fight Minecraft's mobs" setting off (round 25, <see cref="Settings.Infighting"/>) none of this: ULTRAKILL's enemies
    /// go for V1 as in ULTRAKILL, and Minecraft hears of none of them (its mobs have nothing to go for).</item>
    /// </list>
    /// Main thread.
    /// </summary>
    internal sealed class Infighting
    {
        /// <summary>
        /// A type no rule of ULTRAKILL's ties to the stand-ins (Filth, a husk): an enemy's melee or shot takes it on for a moment when it
        /// meets a stand-in (<see cref="Patches"/>), as ULTRAKILL never lets husks hurt husks. The Leviathan never spawns in the Sandbox.
        /// </summary>
        public const EnemyType NoKin = EnemyType.Leviathan;

        /// <summary>How often the enemies go to Minecraft.</summary>
        private const float SendEvery = 0.05f;
        /// <summary>How often an enemy looks for a mob to go for (seconds), and how far it sees one (units: 40 blocks).</summary>
        private const float HuntEvery = 0.5f;
        private const float HuntRange = 80f;
        /// <summary>A mob it's after is kept while it lives and is within this (units), seen or not: around a corner it's still chased.</summary>
        private const float KeepRange = 120f;
        /// <summary>In creative: how long a mob that hurt it stays its target before it looks around again (seconds).</summary>
        private const float GrudgeFor = 3f;
        /// <summary>Minecraft's damage for one of ULTRAKILL's (as for V1's weapons on mobs: Mobs.MobDamage).</summary>
        private const float MobDamage = 10f;
        /// <summary>ULTRAKILL's force for a push of one block a tick from Minecraft (the inverse of MobHits.PUSH; the units come with Coords).</summary>
        private const float ForcePerPush = 20000f;

        /// <summary>
        /// The share of a hit's push that a killing blow from Steve gives the body of a Filth-type enemy (round 38, the user: "when the enemies
        /// are killed by minecraft steve their ragdolls dont get launched quite as far"). Minecraft's knockback (0.4 blocks a tick out and 0.2
        /// up) is a hard shove for ULTRAKILL, about a Feedbacker punch's, and ULTRAKILL throws a dying Filth-type body with ten times a hit's
        /// force (Enemy.GetHurt): with a tenth, the body gets the push a living one would. Demo 56 measured the old push: a Stray's body 53
        /// blocks across (its hips at 88 blocks a second), a Filth's 4.6; at 0.3, 6 to 9 and 0.3 to 3.5. Other enemies get no such
        /// multiple and keep the whole push. Development: {"t":"debug","what":"stevekill","push":share}.
        /// </summary>
        public static float SteveKillPush { get; set; } = 0.1f;

        /// <summary>How long a body Steve killed is watched for how far it goes (s, development: the "steve's kill" log line).</summary>
        private const float WatchBodyFor = 3f;

        /// <summary>The enemy whose melee is meeting a stand-in right now (a patch on SwingCheck2), or null.</summary>
        public static EnemyIdentifier Swinging;

        /// <summary>The type of enemy whose shot is meeting a stand-in right now (a patch on Projectile), or null.</summary>
        public static EnemyType? Shooting;

        /// <summary>
        /// What the swing or shot meeting a stand-in right now would do to V1 (SwingCheck2's and Projectile's own damage on the player),
        /// 0 if neither (patches on them): another player's V1 takes that much (round 35).
        /// </summary>
        public static float AttackOnV1;

        /// <summary>
        /// Another player whose V1 drives it (or this V1) is changed to only this much nearer than the one it's going for (units: 2 blocks),
        /// not back and forth between two about as near.
        /// </summary>
        private const float PlayerMargin = 4f;
        /// <summary>A change of target waits for the attack the enemy is in to end (round 35, the user's rule), but never longer than this (s).</summary>
        private const float LongestWait = 3f;
        /// <summary>A target is kept at least this long (s) before another nearer one takes over.</summary>
        private const float KeepAtLeast = 1f;
        /// <summary>An enemy that died here is still in the looks this long (s), so the other players' copies burst into gore (<see cref="Ghosts"/>).</summary>
        private const float DeadLookFor = 0.5f;

        /// <summary>ULTRAKILL's enemies V1's weapons hit since the last frame (from the DeliverDamage patch).</summary>
        private static readonly HashSet<int> HitByV1 = new HashSet<int>();

        private readonly Link link;
        private readonly Mobs mobs;
        private readonly Dictionary<int, Fighter> fighters = new Dictionary<int, Fighter>();
        private readonly List<int> gone = new List<int>();
        /// <summary>Enemies that died here a moment ago, and until when their look still goes (unscaled time).</summary>
        private readonly Dictionary<int, KeyValuePair<EnemyIdentifier, float>> dying = new Dictionary<int, KeyValuePair<EnemyIdentifier, float>>();
        /// <summary>Enemies handed here from another player's ULTRAKILL (round 36): the health they had there, and the frame they were made in.</summary>
        private readonly Dictionary<EnemyIdentifier, KeyValuePair<float, int>> adopted = new Dictionary<EnemyIdentifier, KeyValuePair<float, int>>();
        /// <summary>Bodies of enemies Steve killed, watched for how far they go (development, round 38).</summary>
        private readonly List<Body> bodies = new List<Body>();
        private float nextSend;
        private bool sentAny;
        /// <summary>The player is in creative or spectator in Minecraft (its "body" message says; survival until it does).</summary>
        private bool creative;

        private sealed class Body
        {
            public EnemyIdentifier Eid;
            public float Until;
            /// <summary>Each part's place at the kill, and the farthest any went across and up from its own, the fastest, and which.</summary>
            public Dictionary<Rigidbody, Vector3> Start;
            public float Out;
            public float Up;
            public float Speed;
            public string Farthest = "-";
            public string Fastest = "-";
            /// <summary>V1 (standing in for Steve) this far from the body at the kill (units), and whether the parts' layers collide with it.</summary>
            public float FromV1;
            public string HitsV1 = "-";
            /// <summary>The body's colliders that were overlapping V1 when it went limp (-1: it wasn't set to pass V1).</summary>
            public int Overlapping = -1;
        }

        private sealed class Fighter
        {
            public EnemyIdentifier Eid;
            public Collider[] Colliders;
            public float NextColliders;
            public float NextHunt;
            /// <summary>The stand-in it's going for (a mob, or since round 35 another player's V1), or null (this V1, or nothing).</summary>
            public StandIn Prey;
            /// <summary>The mob that hurt it last, while no player has since (in creative only until <see cref="GrudgeUntil"/>).</summary>
            public StandIn Grudge;
            public float GrudgeUntil;
            /// <summary>
            /// Round 35: the player who hit it last, while no mob has since: -1 this V1, else the other player's entity id in Minecraft
            /// (its stand-in here); 0 nobody.
            /// </summary>
            public int Shooter;
            /// <summary>It's going for this V1 (ULTRAKILL's own targeting).</summary>
            public bool OnV1;
            /// <summary>When its target last changed, and since when a change has waited for its attack to end (-1: none waiting).</summary>
            public float ChangedAt;
            public float WaitingSince = -1f;
            /// <summary>Its main Animator, which says whether it's in the middle of an attack (<see cref="Attacking"/>).</summary>
            public Animator Anim;
            /// <summary>Its Ignore Player is set by creative here; its own setting from before.</summary>
            public bool IgnoringV1;
            public bool OwnIgnorePlayer;
            public Bounds Box;
        }

        /// <summary>
        /// What an attack of ULTRAKILL's enemies that met another player's stand-in would do to V1: the swing's or shot's own damage on the
        /// player, else ten times what it did to the stand-in (its explosions and beams do a tenth of theirs to enemies).
        /// </summary>
        public static float V1DamageOf(float onEnemy) => AttackOnV1 > 0f ? AttackOnV1 : onEnemy * 10f;

        public Infighting(Link link, Mobs mobs)
        {
            this.link = link;
            this.mobs = mobs;
        }

        public int Count => this.fighters.Count;

        /// <summary>The player is in creative or spectator in Minecraft: V1 is left alone and takes no damage (<see cref="Patches"/>).</summary>
        public bool Creative => this.creative;

        /// <summary>
        /// V1 mode is off (round 36): V1 waits at Steve's feet. Since round 37 it stands in for Steve there, and ULTRAKILL's enemies go for
        /// it as for V1 (their hits are Steve's, Patches). Set by Arena every frame.
        /// </summary>
        public bool Steve { get; set; }

        /// <summary>Development (SteveParry.AutoParry): one of the enemies within <paramref name="units"/> of <paramref name="at"/> can be parried now.</summary>
        public bool AnyParryableNear(Vector3 at, float units)
        {
            foreach (Fighter f in this.fighters.Values)
            {
                Enemy body = f.Eid != null ? f.Eid.GetComponent<Enemy>() : null;
                if (body != null && (body.parryable || body.partiallyParryable) && Vector3.Distance(Centre(f), at) < units)
                {
                    return true;
                }
            }

            return false;
        }

        /// <summary>
        /// Which of ULTRAKILL's enemies hurt the V1 at <paramref name="at"/> (round 37, for Steve's damage in Minecraft): the one whose melee
        /// it is, else the nearest going for V1, else the nearest; 0 if none.
        /// </summary>
        public int AttackerOfV1(Vector3 at)
        {
            if (Swinging != null)
            {
                return Swinging.GetInstanceID();
            }

            int best = 0;
            float bestScore = float.MaxValue;
            foreach (KeyValuePair<int, Fighter> pair in this.fighters)
            {
                EnemyIdentifier eid = pair.Value.Eid;
                if (eid == null || eid.dead)
                {
                    continue;
                }

                float score = Vector3.Distance(Centre(pair.Value), at) + (pair.Value.OnV1 ? 0f : 1000f);
                if (score < bestScore)
                {
                    best = pair.Key;
                    bestScore = score;
                }
            }

            return best;
        }

        /// <summary>Minecraft has said the game mode since this ULTRAKILL started (<see cref="Cheats"/> waits for it).</summary>
        public bool GameModeKnown { get; private set; }

        /// <summary>From the DeliverDamage patch: a hit from V1's weapon on one of ULTRAKILL's enemies (sourceWeapon, as ULTRAKILL tells).</summary>
        public static void OnV1Hit(EnemyIdentifier eid)
        {
            HitByV1.Add(eid.GetInstanceID());
        }

        /// <summary>{"t":"body",...,"gm":Minecraft's game mode} (sent on a change and once a second while V1 plays).</summary>
        public void OnGameMode(string mode)
        {
            bool creative = mode == "creative" || mode == "spectator";
            this.GameModeKnown |= mode != null;
            if (mode == null || creative == this.creative)
            {
                return;
            }

            this.creative = creative;
            Plugin.Log.LogInfo("infighting: the player is in " + mode + ": ULTRAKILL's enemies " + (creative ? "go for Minecraft's mobs and leave V1 alone" : "go for V1, and for a mob that hurts them"));
        }

        /// <summary>Every frame while the Sandbox is attached and Minecraft linked.</summary>
        public void Update(bool active)
        {
            if (!active)
            {
                this.Clear();
                return;
            }

            this.Track();
            this.WatchBodies();
            this.AdoptedHealth();
            bool fight = Settings.Infighting;
            NewMovement player = MonoSingleton<NewMovement>.Instance;
            // this V1 is one of the players its enemies go for, unless it's in creative (or lies dead); with Steve at the controls it waits at
            // his feet and stands in for him (round 37: "enemies should be able to attack steve")
            bool v1 = !this.creative && player != null && !player.dead;
            foreach (Fighter f in this.fighters.Values)
            {
                this.Decide(f, fight, v1, player);
            }

            HitByV1.Clear();

            if (Time.unscaledTime >= this.nextSend)
            {
                this.nextSend = Time.unscaledTime + SendEvery;
                this.Send(fight);
            }
        }

        /// <summary>
        /// Whom one of ULTRAKILL's enemies goes for, every frame (round 35 put the players in, the user's rule: "the nearest player, or the
        /// last person who shot them provided they aren't actively attacking the other player"):
        /// <list type="number">
        /// <item>whoever hurt it last: a player (this V1, or another player's V1 here, <see cref="OnHurt"/>), or with fights on a Minecraft
        /// mob (in creative only for <see cref="GrudgeFor"/>), while that one lives and is near;</item>
        /// <item>else the nearest player with V1 in control (this V1 unless in creative; other players' stand-ins, flag 32), changing to
        /// another only when that one is <see cref="PlayerMargin"/> nearer;</item>
        /// <item>else, with fights on, the nearest of Minecraft's mobs it sees (in creative, where it leaves this V1 alone);</item>
        /// <item>else nothing: it waits (in creative, with no player or mob about; round 25c).</item>
        /// </list>
        /// A change waits while the enemy is in the middle of an attack (<see cref="Attacking"/>), up to <see cref="LongestWait"/>.
        /// </summary>
        private void Decide(Fighter f, bool fight, bool v1, NewMovement player)
        {
            EnemyIdentifier eid = f.Eid;
            int id = eid.GetInstanceID();
            if (HitByV1.Contains(id))
            {
                if (f.Grudge != null || f.Shooter != -1)
                {
                    Plugin.Log.LogInfo("infighting: " + eid.enemyType + " " + id + " was hurt by V1: it goes for V1");
                }

                f.Shooter = -1;
                f.Grudge = null;
            }

            // 1. whoever hurt it last
            bool wantV1 = false;
            StandIn want = null;
            if (f.Shooter == -1)
            {
                wantV1 = v1;
            }
            else if (f.Shooter > 0)
            {
                StandIn s = this.mobs.Get(f.Shooter);
                if (IsPlayer(s) && Near(f, s))
                {
                    want = s;
                }
                else
                {
                    Plugin.Log.LogInfo("infighting: " + eid.enemyType + " " + id + "'s player " + f.Shooter + " is gone or far: it goes for the nearest player");
                    f.Shooter = 0;
                }
            }

            if (!wantV1 && want == null && f.Grudge != null)
            {
                if (fight && Near(f, f.Grudge) && Time.time < f.GrudgeUntil)
                {
                    want = f.Grudge;
                }
                else
                {
                    Plugin.Log.LogInfo("infighting: " + eid.enemyType + " " + id + "'s mob " + f.Grudge.Id + " is " + (f.Grudge.Eid.dead ? "dead" : "gone, far or forgiven") + ": it goes for the nearest player");
                    f.Grudge = null;
                }
            }

            // 2. the nearest player
            if (!wantV1 && want == null)
            {
                this.NearestPlayer(f, v1, player, out wantV1, out want);
            }

            // 3. with fights on, the nearest mob it sees (looked for twice a second, kept meanwhile)
            if (!wantV1 && want == null && fight)
            {
                bool hunting = f.Prey != null && !IsPlayer(f.Prey) && Near(f, f.Prey);
                if (hunting && Time.time < f.NextHunt)
                {
                    want = f.Prey;
                }
                else
                {
                    f.NextHunt = Time.time + HuntEvery;
                    want = hunting ? f.Prey : this.Nearest(f);
                }
            }

            // a change waits for the attack it's in (and a new target is kept a moment)
            bool change = wantV1 != f.OnV1 || want != f.Prey;
            bool started = f.ChangedAt > 0f;
            bool currentGood = f.OnV1 ? v1 : f.Prey != null && Near(f, f.Prey);
            if (!change)
            {
                f.WaitingSince = -1f;
            }
            else if (started && currentGood && (Time.time - f.ChangedAt < KeepAtLeast || Attacking(f)))
            {
                if (f.WaitingSince < 0f)
                {
                    f.WaitingSince = Time.time;
                }

                if (Time.time - f.WaitingSince < LongestWait)
                {
                    wantV1 = f.OnV1;
                    want = f.Prey;
                    change = false;
                }
            }

            if (change)
            {
                // why, for the log: how far it and this V1 are, whether it hit it last, how long the change waited
                Vector3 eye = Centre(f);
                string why = "";
                if (wantV1 || want != null)
                {
                    why += ", " + (Vector3.Distance(eye, wantV1 ? player.transform.position : want.BodyBox.transform.position) / Coords.Scale).ToString("0.0") + " blocks off";
                }

                if (!wantV1 && player != null)
                {
                    why += ", V1 " + (Vector3.Distance(eye, player.transform.position) / Coords.Scale).ToString("0.0") + " blocks off";
                }

                if ((wantV1 && f.Shooter == -1) || (want != null && f.Shooter == want.Id))
                {
                    why += ", which hit it last";
                }

                if (f.WaitingSince >= 0f)
                {
                    why += " (after waiting " + (Time.time - f.WaitingSince).ToString("0.00") + " s for its attack to end)";
                }

                f.ChangedAt = Time.time;
                f.WaitingSince = -1f;
                Plugin.Log.LogInfo("infighting: " + eid.enemyType + " " + id + " goes for " + (wantV1 ? "V1" : want == null ? "nothing: it waits" : IsPlayer(want) ? "player " + want.Id + "'s V1" : "mob " + want.Id) + why);
            }
            else if (f.ChangedAt <= 0f)
            {
                f.ChangedAt = Time.time;
            }

            f.OnV1 = wantV1;
            if (wantV1)
            {
                // ULTRAKILL's own targeting
                this.IgnoreV1(f, false);
                if (f.Prey != null)
                {
                    this.Release(f);
                }
            }
            else if (want != null)
            {
                this.IgnoreV1(f, this.creative);
                this.Chase(f, want);
            }
            else
            {
                this.IgnoreV1(f, true);
                if (f.Prey != null)
                {
                    this.Release(f);
                }
            }
        }

        /// <summary>Another player's stand-in with that player's V1 in control (flag 32), alive.</summary>
        private static bool IsPlayer(StandIn s) => s != null && s.Player && s.V1 && !s.Eid.dead;

        /// <summary>The nearest player with V1 in control: this V1 (if it may be gone for) or another player's stand-in; the current one kept unless another is clearly nearer.</summary>
        private void NearestPlayer(Fighter f, bool v1, NewMovement player, out bool wantV1, out StandIn want)
        {
            Vector3 eye = Centre(f);
            wantV1 = false;
            want = null;
            float best = KeepRange;
            if (v1)
            {
                wantV1 = true;
                best = Vector3.Distance(eye, player.transform.position) - (f.OnV1 ? PlayerMargin : 0f);
            }

            foreach (StandIn s in this.mobs.All)
            {
                if (!IsPlayer(s))
                {
                    continue;
                }

                float d = Vector3.Distance(eye, s.BodyBox.transform.position) - (f.Prey == s ? PlayerMargin : 0f);
                if (d < best)
                {
                    best = d;
                    wantV1 = false;
                    want = s;
                }
            }
        }

        /// <summary>
        /// In the middle of an attack, as far as can be told for any enemy: its main Animator plays a state that doesn't loop (an attack, a
        /// windup) and hasn't reached its end. Walking, running and standing loop.
        /// </summary>
        private static bool Attacking(Fighter f)
        {
            if (f.Anim == null)
            {
                f.Anim = f.Eid.GetComponentInChildren<Animator>();
            }

            Animator anim = f.Anim;
            if (anim == null || !anim.isActiveAndEnabled || anim.runtimeAnimatorController == null)
            {
                return false;
            }

            AnimatorStateInfo info = anim.GetCurrentAnimatorStateInfo(0);
            return !info.loop && info.normalizedTime < 1f;
        }

        /// <summary>ULTRAKILL's living enemies (not the stand-ins), as the enemy tracker has them.</summary>
        private void Track()
        {
            EnemyTracker tracker = MonoSingleton<EnemyTracker>.Instance;
            var seen = new HashSet<int>();
            if (tracker != null)
            {
                foreach (EnemyIdentifier eid in tracker.enemies)
                {
                    if (eid == null || eid.dead || !eid.gameObject.activeInHierarchy || eid.GetComponent<StandIn>() != null)
                    {
                        continue;
                    }

                    int id = eid.GetInstanceID();
                    seen.Add(id);
                    if (!this.fighters.ContainsKey(id))
                    {
                        SandboxTools.FitToMinecraft(eid);
                        this.fighters[id] = new Fighter { Eid = eid, NextHunt = Time.time + Random.Range(0f, HuntEvery) };
                        Plugin.Log.LogInfo("infighting: " + eid.enemyType + " " + id + " is about (health " + eid.health.ToString("0.##") + "); it goes for " + (this.creative ? "Minecraft's mobs" : "V1"));
                    }
                }
            }

            this.gone.Clear();
            foreach (KeyValuePair<int, Fighter> e in this.fighters)
            {
                if (!seen.Contains(e.Key))
                {
                    this.gone.Add(e.Key);
                }
            }

            foreach (int id in this.gone)
            {
                EnemyIdentifier eid = this.fighters[id].Eid;
                if (eid != null && eid.dead)
                {
                    // the other players' copies of it burst into gore (Ghosts)
                    this.dying[id] = new KeyValuePair<EnemyIdentifier, float>(eid, Time.unscaledTime + DeadLookFor);
                }

                this.fighters.Remove(id);
            }
        }

        /// <summary>The mob is alive and within reach of the chase.</summary>
        private static bool Near(Fighter f, StandIn s) => s != null && !s.Eid.dead && Vector3.Distance(Centre(f), s.BodyBox.transform.position) <= KeepRange;

        /// <summary>
        /// In creative it ignores V1 as ULTRAKILL's own Ignore Player option makes it (no target on V1, and V1's hits don't turn it):
        /// set here, and its own setting put back afterwards.
        /// </summary>
        private void IgnoreV1(Fighter f, bool ignore)
        {
            if (ignore == f.IgnoringV1)
            {
                return;
            }

            if (ignore)
            {
                f.OwnIgnorePlayer = f.Eid.ignorePlayer;
                f.Eid.ignorePlayer = true;
            }
            else
            {
                f.Eid.ignorePlayer = f.OwnIgnorePlayer;
            }

            f.IgnoringV1 = ignore;
        }

        private StandIn Nearest(Fighter f)
        {
            Vector3 eye = Centre(f);
            int environment = LayerMaskDefaults.Get(LMD.Environment);
            StandIn best = null;
            float bestDistance = HuntRange;
            foreach (StandIn s in this.mobs.All)
            {
                // Minecraft's mobs only: players are gone for as players, and ULTRAKILL's enemies (another player's) aren't fought
                if (s == null || s.Eid.dead || s.Player || s.Ghost)
                {
                    continue;
                }

                Vector3 at = s.BodyBox.transform.position;
                float d = Vector3.Distance(eye, at);
                if (d < bestDistance && !Physics.Linecast(eye, at, environment, QueryTriggerInteraction.Ignore))
                {
                    best = s;
                    bestDistance = d;
                }
            }

            return best;
        }

        /// <summary>
        /// ULTRAKILL's targeting on the stand-in: its target (on the stand-in's body, so it aims and walks to its middle) and its
        /// fallback target, which with prioritizePlayerOverFallback off keeps EnemyIdentifier.UpdateTarget from turning it to V1.
        /// </summary>
        private void Chase(Fighter f, StandIn s)
        {
            EnemyIdentifier eid = f.Eid;
            f.Prey = s;
            Transform body = s.BodyBox.transform;
            eid.prioritizePlayerOverFallback = false;
            eid.fallbackTarget = body;
            if (eid.target == null || eid.target.isPlayer || eid.target.enemyIdentifier != s.Eid || !eid.target.isValid)
            {
                eid.target = new EnemyTarget(s.Eid) { targetTransform = body, rigidbody = s.Rigidbody };
            }
        }

        /// <summary>Back to ULTRAKILL's own: V1 again, as long as it doesn't ignore V1.</summary>
        private void Release(Fighter f)
        {
            EnemyIdentifier eid = f.Eid;
            f.Prey = null;
            if (eid.fallbackTarget != null && eid.fallbackTarget.GetComponentInParent<StandIn>() != null)
            {
                eid.fallbackTarget = null;
            }

            eid.prioritizePlayerOverFallback = true;
            if (eid.target != null && eid.target.isEnemy && eid.target.enemyIdentifier != null && eid.target.enemyIdentifier.GetComponent<StandIn>() != null)
            {
                eid.target = null;
            }
        }

        /// <summary>Where it looks from: the middle of its box (an enemy's own transform is at its feet).</summary>
        private static Vector3 Centre(Fighter f) => f.Box.size != Vector3.zero ? f.Box.center : f.Eid.GetCenter().position;

        /// <summary>
        /// The enemies to Minecraft, at their boxes' size, whether its mobs fight them (round 35: sent whatever the setting, for the other
        /// players; with "fight":false Minecraft's mobs leave them alone), and while other players' V1s are near, how each looks
        /// (<see cref="Ghosts.Look"/>; one that just died too, once more). One empty list after the last goes.
        /// </summary>
        private void Send(bool fight)
        {
            var e = new JArray();
            var looks = new JArray();
            // only another player's ULTRAKILL draws them, and only while that player's V1 is near (and drawn here), or (round 36) one that
            // another V1 is fighting, which may be handed to it
            bool others = Arena.Current != null && Arena.Current.Puppets.Count > 0;
            foreach (KeyValuePair<int, Fighter> pair in this.fighters)
            {
                Fighter f = pair.Value;
                if (others || EnemyKeeper.Watched.Contains(pair.Key))
                {
                    JObject look = Ghosts.Look(pair.Key, f.Eid, false);
                    if (look != null)
                    {
                        looks.Add(look);
                    }
                }

                f.Box = this.Box(f);
                Bounds b = f.Box;
                Coords.ToMinecraft(new Vector3(b.center.x, b.min.y, b.center.z), out double x, out double y, out double z);
                e.Add(pair.Key);
                e.Add(System.Math.Round(x, 3));
                e.Add(System.Math.Round(y, 3));
                e.Add(System.Math.Round(z, 3));
                e.Add(System.Math.Round(Mathf.Clamp(Mathf.Max(b.size.x, b.size.z) / Coords.Scale, 0.3f, 8f), 2));
                e.Add(System.Math.Round(Mathf.Clamp(b.size.y / Coords.Scale, 0.3f, 12f), 2));
            }

            this.gone.Clear();
            foreach (KeyValuePair<int, KeyValuePair<EnemyIdentifier, float>> d in this.dying)
            {
                if (Time.unscaledTime > d.Value.Value || d.Value.Key == null)
                {
                    this.gone.Add(d.Key);
                }
                else if (others)
                {
                    JObject look = Ghosts.Look(d.Key, d.Value.Key, true);
                    if (look != null)
                    {
                        looks.Add(look);
                    }
                }
            }

            foreach (int id in this.gone)
            {
                this.dying.Remove(id);
            }

            if (e.Count == 0 && looks.Count == 0 && !this.sentAny)
            {
                return;
            }

            this.link.Send(new JObject { ["t"] = "ukenemies", ["e"] = e, ["fight"] = fight, ["look"] = looks });
            this.sentAny = e.Count > 0 || looks.Count > 0;
        }

        /// <summary>The enemy's box: its hitboxes and its own collider together (refreshed every 2 s: limbs come off).</summary>
        private Bounds Box(Fighter f)
        {
            if (f.Colliders == null || Time.time >= f.NextColliders)
            {
                f.NextColliders = Time.time + 2f;
                var list = new List<Collider>();
                foreach (Collider c in f.Eid.GetComponentsInChildren<Collider>())
                {
                    int layer = c.gameObject.layer;
                    if (layer == 10 || layer == 11 || layer == 12)
                    {
                        list.Add(c);
                    }
                }

                f.Colliders = list.ToArray();
            }

            bool any = false;
            var b = new Bounds();
            foreach (Collider c in f.Colliders)
            {
                if (c == null || !c.enabled || !c.gameObject.activeInHierarchy)
                {
                    continue;
                }

                if (!any)
                {
                    b = c.bounds;
                    any = true;
                }
                else
                {
                    b.Encapsulate(c.bounds);
                }
            }

            return any ? b : new Bounds(f.Eid.GetCenter().position, new Vector3(1f, 3.5f, 1f));
        }

        /// <summary>
        /// {"t":"ukhurt","id":enemy,"dmg":Minecraft damage,"by":the Minecraft mob,"explosion":bool,"projectile":bool,"f":[push in
        /// blocks]}: a Minecraft mob (or its arrow, or a creeper's blast) hurt one of ULTRAKILL's enemies. Damage as from another enemy
        /// (no weapon: it doesn't turn to V1 for it), blood and death as ULTRAKILL's own; and it goes for that mob, as Minecraft's mobs
        /// fight back (in survival until the mob is gone or V1 hurts it; in creative for a moment, then the nearest again).
        /// </summary>
        public void OnHurt(JObject m)
        {
            int id = (int?)m["id"] ?? 0;
            if (!this.fighters.TryGetValue(id, out Fighter f) || f.Eid == null || f.Eid.dead)
            {
                return;
            }

            float damage = ((float?)m["dmg"] ?? 0f) / MobDamage;
            var push = (JArray)m["f"];
            Vector3 force = push != null && push.Count == 3 ? Coords.OffsetToUnity((float)push[0], (float)push[1], (float)push[2]) * ForcePerPush : Vector3.zero;
            bool explosion = (bool?)m["explosion"] ?? false;
            EnemyIdentifier eid = f.Eid;
            float before = eid.health;
            int by = (int?)m["by"] ?? 0;
            bool player = (bool?)m["player"] ?? false;
            // a player as Steve (the server says so since round 38; "self": this player): a killing blow pushes the body only a little
            bool steve = player && (((bool?)m["steve"] ?? false) || ((bool?)m["self"] ?? false));
            Enemy husk = eid.GetComponent<Enemy>();
            if (steve && husk != null && husk.IsZombie() && Lethal(eid, damage))
            {
                force *= SteveKillPush;
            }

            Vector3 from = eid.transform.position;
            // as from another enemy whoever it was: a weapon's hitter would give this V1 the style for another player's hit
            eid.hitter = "enemy";
            eid.DeliverDamage(eid.gameObject, force, Centre(f), damage, false, 0f, null, false, explosion);
            if (steve && eid.dead && before > 0f)
            {
                var body = new Body { Eid = eid, Until = Time.time + WatchBodyFor, Start = new Dictionary<Rigidbody, Vector3>(), Overlapping = LastPassOverlapping };
                LastPassOverlapping = -1;
                foreach (Rigidbody part in eid.GetComponentsInChildren<Rigidbody>())
                {
                    body.Start[part] = part.position;
                }

                NewMovement v1 = MonoSingleton<NewMovement>.Instance;
                if (v1 != null)
                {
                    body.FromV1 = Vector3.Distance(v1.transform.position, from);
                    var layers = new HashSet<int>();
                    foreach (Rigidbody part in body.Start.Keys)
                    {
                        layers.Add(part.gameObject.layer);
                    }

                    var hits = new List<string>();
                    foreach (int layer in layers)
                    {
                        hits.Add(LayerMask.LayerToName(layer) + (Physics.GetIgnoreLayerCollision(layer, v1.gameObject.layer) ? " no" : " yes"));
                    }

                    body.HitsV1 = string.Join(", ", hits);
                }

                this.bodies.Add(body);
            }

            Plugin.Log.LogInfo("infighting: " + (player ? ((bool?)m["self"] ?? false) ? "this player as Steve" : "player " + by : "Minecraft's mob " + by) + " hurt " + eid.enemyType + " " + id + " for " + damage.ToString("0.###")
                + " (health " + before.ToString("0.##") + " -> " + eid.health.ToString("0.##") + (eid.dead ? ", dead" : "") + ")");
            if (player)
            {
                // this player as Steve (round 37, "self": his sword or arrow): the enemy goes for the V1 standing in for him
                if ((bool?)m["self"] ?? false)
                {
                    f.Shooter = eid.dead ? 0 : -1;
                    f.Grudge = null;
                    return;
                }

                // another player's V1 (round 35), or since round 37 another player as Steve: its kill is its own (style there), or the enemy
                // goes for that player from now on
                if (eid.dead)
                {
                    this.link.Send(new JObject { ["t"] = "ukkilled", ["id"] = id, ["by"] = by });
                }
                else
                {
                    f.Shooter = by;
                    f.Grudge = null;
                }

                return;
            }

            StandIn attacker = this.mobs.Get(by);
            if (eid.dead || attacker == null || attacker.Eid.dead)
            {
                return;
            }

            if (f.Grudge != attacker)
            {
                Plugin.Log.LogInfo("infighting: " + eid.enemyType + " " + id + " goes for mob " + by + ", which hurt it");
            }

            // whoever hurt it last (Decide): in creative only for a moment, then the nearest again
            f.Grudge = attacker;
            f.GrudgeUntil = this.creative ? Time.time + GrudgeFor : float.MaxValue;
            f.Shooter = 0;
        }

        /// <summary>
        /// The colliders of <paramref name="body"/> no longer meet V1's (round 38, <see cref="Patches"/>: a body that goes limp while V1 stands
        /// in for Steve). Returns how many of the body's colliders were overlapping V1 then (development, for the "steve's kill" line).
        /// </summary>
        public static int PassV1(GameObject body)
        {
            NewMovement v1 = MonoSingleton<NewMovement>.Instance;
            if (v1 == null || body == null)
            {
                return 0;
            }

            int overlapping = 0;
            Collider[] own = v1.GetComponentsInChildren<Collider>(true);
            foreach (Collider part in body.GetComponentsInChildren<Collider>(true))
            {
                if (part.isTrigger)
                {
                    continue;
                }

                bool overlaps = false;
                foreach (Collider mine in own)
                {
                    if (mine.isTrigger)
                    {
                        continue;
                    }

                    overlaps |= part.enabled && mine.enabled && Physics.ComputePenetration(part, part.transform.position, part.transform.rotation, mine, mine.transform.position, mine.transform.rotation, out _, out _);
                    Physics.IgnoreCollision(part, mine, true);
                }

                overlapping += overlaps ? 1 : 0;
            }

            LastPassOverlapping = overlapping;
            return overlapping;
        }

        /// <summary>Development: how many colliders of the last body <see cref="PassV1"/> took were overlapping V1 then.</summary>
        public static int LastPassOverlapping = -1;

        /// <summary>Whether <paramref name="damage"/> kills <paramref name="eid"/>, as Enemy.GetHurt counts it (a Filth-type enemy off the ground takes half again).</summary>
        private static bool Lethal(EnemyIdentifier eid, float damage)
        {
            Enemy body = eid.GetComponent<Enemy>();
            float bonus = body != null && body.IsZombie() && !body.grounded ? 1.5f : 1f;
            return damage * bonus >= eid.health;
        }

        /// <summary>Development (round 38): how far the bodies of the enemies Steve killed went in their first seconds, to the log.</summary>
        private void WatchBodies()
        {
            for (int i = this.bodies.Count - 1; i >= 0; i--)
            {
                Body b = this.bodies[i];
                foreach (KeyValuePair<Rigidbody, Vector3> pair in b.Start)
                {
                    Rigidbody part = pair.Key;
                    if (part == null)
                    {
                        continue;
                    }

                    Vector3 d = part.position - pair.Value;
                    float across = new Vector2(d.x, d.z).magnitude;
                    if (across > b.Out)
                    {
                        b.Out = across;
                        b.Farthest = part.name;
                    }

                    b.Up = Mathf.Max(b.Up, d.y);
                    if (!part.isKinematic && part.velocity.magnitude > b.Speed)
                    {
                        b.Speed = part.velocity.magnitude;
                        b.Fastest = part.name;
                    }
                }

                if (b.Eid == null || Time.time >= b.Until)
                {
                    Plugin.Log.LogInfo("infighting: steve's kill: of its " + b.Start.Count + " parts, the farthest (" + b.Farthest + ") went " + (b.Out / Coords.Scale).ToString("0.0") + " blocks across, the highest "
                        + (b.Up / Coords.Scale).ToString("0.0") + " up, the fastest (" + b.Fastest + ") " + (b.Speed / Coords.Scale).ToString("0") + " blocks a second; V1 was "
                        + (b.FromV1 / Coords.Scale).ToString("0.0") + " blocks off (parts that collide with it: " + b.HitsV1 + (b.Overlapping < 0 ? "; not set to pass it" : "; set to pass it, " + b.Overlapping + " overlapping it then") + "); push " + SteveKillPush.ToString("0.##"));
                    this.bodies.RemoveAt(i);
                }
            }
        }

        /// <summary>
        /// {"t":"watched","ids":[...]} (round 36): the enemies here another player's V1 is fighting. They don't sleep however far this V1 goes
        /// (<see cref="EnemyKeeper.Watched"/>), and their looks go out whether or not that V1 is drawn here; if this V1 goes too far from one,
        /// Minecraft hands it to that player (<see cref="OnRelease"/>).
        /// </summary>
        public void OnWatched(JObject m)
        {
            var ids = new HashSet<int>();
            if (m["ids"] is JArray a)
            {
                foreach (JToken t in a)
                {
                    ids.Add((int)t);
                }
            }

            if (!ids.SetEquals(EnemyKeeper.Watched))
            {
                Plugin.Log.LogInfo("infighting: another player's V1 is fighting " + ids.Count + " of the enemies here" + (ids.Count > 0 ? " (" + string.Join(", ", ids) + ")" : "")
                    + ": they stay awake however far V1 goes");
            }

            EnemyKeeper.Watched.Clear();
            EnemyKeeper.Watched.UnionWith(ids);
        }

        /// <summary>
        /// {"t":"release","id":enemy,"to":player} (round 36, the user's report: "if that player dies the enemy will disappear even if the other
        /// player is fighting the enemy"): this V1 went far from an enemy another player's V1 is fighting (a respawn at the world spawn, a
        /// long walk), and that player's ULTRAKILL has made it from its look (<see cref="OnAdopt"/>): this one goes, quietly (no death, no
        /// gore). Before round 36 it went to sleep here and was gone from every game.
        /// </summary>
        public void OnRelease(JObject m)
        {
            int id = (int?)m["id"] ?? 0;
            EnemyKeeper.Watched.Remove(id);
            if (!this.fighters.TryGetValue(id, out Fighter f) || f.Eid == null)
            {
                return;
            }

            EnemyIdentifier eid = f.Eid;
            if (f.Prey != null)
            {
                this.Release(f);
            }

            this.fighters.Remove(id);
            var spawned = eid.GetComponentInParent<Sandbox.EnemySpawnableInstance>();
            GameObject go = spawned != null ? spawned.gameObject : eid.gameObject;
            // switched off at once (Destroy waits for the frame's end), so nothing lists it meanwhile
            go.SetActive(false);
            Object.Destroy(go);
            Plugin.Log.LogInfo("infighting: " + eid.enemyType + " " + id + " (health " + eid.health.ToString("0.##") + ") goes to " + ((string)m["to"] ?? "another player") + "'s ULTRAKILL: V1 went far from it");
        }

        /// <summary>
        /// {"t":"adopt","look":{...},"from":player} (round 36): another player's enemy this V1 is fighting comes here, because its owner's V1
        /// went far from it or the owner left. It's made from its look as the Sandbox arm makes one (its spawnable, where and how it was
        /// turned), with the health it had there (set once it has started), and is this ULTRAKILL's own from then on.
        /// </summary>
        public void OnAdopt(JObject m)
        {
            var look = m["look"] as JObject;
            string key = look != null ? (string)look["k"] : null;
            SpawnableObject source = Ghosts.Find(key);
            if (source == null || source.gameObject == null || !(look["p"] is JArray p) || p.Count != 3 || !Coords.HasOrigin)
            {
                Plugin.Log.LogWarning("infighting: another player's " + (key ?? "enemy") + " was to come here, but there's no spawnable of that kind (or no place for it)");
                return;
            }

            Vector3 at = Coords.ToUnity((double)p[0], (double)p[1], (double)p[2]);
            Quaternion rotation = look["r"] is JArray r && r.Count == 3 ? Quaternion.Euler((float)r[0], (float)r[1], (float)r[2]) : source.gameObject.transform.rotation;
            GameObject go = Object.Instantiate(source.gameObject, at, rotation);
            (go.GetComponent<Sandbox.EnemySpawnableInstance>() ?? go.AddComponent<Sandbox.EnemySpawnableInstance>()).sourceObject = source;
            MonoSingleton<SandboxNavmesh>.Instance?.EnsurePositionWithinBounds(at);
            if (go.TryGetComponent(out Sandbox.SpawnableInstance instance) && source.defaultSettings != null && source.defaultSettings.Length != 0)
            {
                instance.ApplyAlterOptions(source.defaultSettings);
            }

            go.SetActive(true);
            EnemyIdentifier eid = go.GetComponentInChildren<EnemyIdentifier>(true);
            float hp = (float?)look["hp"] ?? 0f;
            if (eid != null && hp > 0f)
            {
                this.adopted[eid] = new KeyValuePair<float, int>(hp, Time.frameCount);
            }

            Coords.ToMinecraft(at, out double x, out double y, out double z);
            Plugin.Log.LogInfo("infighting: " + ((string)m["from"] ?? "another player") + "'s " + key + " comes here (health there " + hp.ToString("0.##") + ") at " + x.ToString("0.0") + " "
                + y.ToString("0.0") + " " + z.ToString("0.0") + ": its owner's V1 went far, and this one is fighting it");
        }

        /// <summary>An adopted enemy's health as it was there, once it has started (its own Start sets it from its kind's).</summary>
        private void AdoptedHealth()
        {
            if (this.adopted.Count == 0)
            {
                return;
            }

            var done = new List<EnemyIdentifier>();
            foreach (KeyValuePair<EnemyIdentifier, KeyValuePair<float, int>> a in this.adopted)
            {
                EnemyIdentifier eid = a.Key;
                if (eid == null)
                {
                    done.Add(eid);
                    continue;
                }

                if (Time.frameCount <= a.Value.Value + 1)
                {
                    continue;
                }

                done.Add(eid);
                float before = eid.health;
                Enemy enemy = eid.GetComponent<Enemy>();
                if (enemy != null && a.Value.Key < enemy.health)
                {
                    enemy.health = a.Value.Key;
                }

                eid.ForceGetHealth();
                Plugin.Log.LogInfo("infighting: the " + eid.enemyType + " that came here has health " + eid.health.ToString("0.##") + " (it started with " + before.ToString("0.##") + ")");
            }

            foreach (EnemyIdentifier eid in done)
            {
                this.adopted.Remove(eid);
            }
        }

        /// <summary>
        /// Which of ULTRAKILL's enemies hit stand-in <paramref name="s"/> (hitter "enemy"), for Minecraft: the one whose melee it is
        /// (<see cref="Swinging"/>), else the nearest going for it (of the shot's type, for a shot), else the nearest; 0 if none.
        /// </summary>
        public int AttackerOf(StandIn s)
        {
            if (Swinging != null)
            {
                return Swinging.GetInstanceID();
            }

            int best = 0;
            float bestScore = float.MaxValue;
            foreach (KeyValuePair<int, Fighter> pair in this.fighters)
            {
                EnemyIdentifier eid = pair.Value.Eid;
                if (eid == null || eid.dead || (Shooting.HasValue && eid.enemyType != Shooting.Value))
                {
                    continue;
                }

                // those going for it come first
                float score = Vector3.Distance(Centre(pair.Value), s.BodyBox.transform.position) + (pair.Value.Prey == s ? 0f : 1000f);
                if (score < bestScore)
                {
                    best = pair.Key;
                    bestScore = score;
                }
            }

            return best;
        }

        public void Clear()
        {
            foreach (Fighter f in this.fighters.Values)
            {
                if (f.Eid != null)
                {
                    this.IgnoreV1(f, false);
                    if (f.Prey != null)
                    {
                        this.Release(f);
                    }
                }
            }

            this.fighters.Clear();
            this.dying.Clear();
            this.adopted.Clear();
            EnemyKeeper.Watched.Clear();
            if (this.sentAny)
            {
                this.link.Send(new JObject { ["t"] = "ukenemies", ["e"] = new JArray(), ["look"] = new JArray() });
                this.sentAny = false;
            }
        }

        /// <summary>The Sandbox went away, and its enemies with it.</summary>
        public void Detach()
        {
            this.fighters.Clear();
            HitByV1.Clear();
        }

        /// <summary>Development ({"t":"debug","what":"targets"}): whom each of ULTRAKILL's enemies is after, to the log.</summary>
        public void ProbeTargets()
        {
            var sb = new System.Text.StringBuilder("targets probe (" + (this.creative ? "creative" : "survival") + "):");
            foreach (KeyValuePair<int, Fighter> pair in this.fighters)
            {
                EnemyIdentifier eid = pair.Value.Eid;
                if (eid == null)
                {
                    continue;
                }

                EnemyTarget t = eid.target;
                StandIn s = t != null && t.isEnemy && t.enemyIdentifier != null ? t.enemyIdentifier.GetComponent<StandIn>() : null;
                string after = t == null || !t.isValid ? "nothing" : t.isPlayer ? "V1" : s != null ? "mob " + s.Id : "something else";
                sb.Append(" " + eid.enemyType + " " + pair.Key + " (health " + eid.health.ToString("0.##") + "): after " + after
                    + (pair.Value.Grudge != null ? ", hurt by mob " + pair.Value.Grudge.Id : "") + (eid.ignorePlayer ? ", ignores V1" : ""));
                // round 37: whether it can see and reach V1 (standing in for Steve)
                NewMovement v1 = MonoSingleton<NewMovement>.Instance;
                UnityEngine.AI.NavMeshAgent agent = eid.GetComponent<UnityEngine.AI.NavMeshAgent>();
                if (v1 != null)
                {
                    sb.Append(", " + (Vector3.Distance(eid.transform.position, v1.transform.position) / Coords.Scale).ToString("0.0") + " blocks from V1");
                }

                if (agent != null)
                {
                    sb.Append(", agent " + (agent.enabled ? "on" : "off") + (agent.enabled && agent.isOnNavMesh ? " on the navmesh, path " + agent.pathStatus + (agent.hasPath ? " " + agent.remainingDistance.ToString("0.0") : " none") : ""));
                }

                ZombieMelee melee = eid.GetComponent<ZombieMelee>();
                if (melee != null)
                {
                    var tm = HarmonyLib.Traverse.Create(melee);
                    sb.Append(", melee: vision " + tm.Property("hasVision").GetValue() + ", cooldown " + tm.Field("coolDown").GetValue() + ", in action " + tm.Field("inAction").GetValue());
                }

                Enemy body = eid.GetComponent<Enemy>();
                if (body != null)
                {
                    sb.Append(", grounded " + HarmonyLib.Traverse.Create(body).Field("grounded").GetValue());
                }

                sb.Append(";");
            }

            Plugin.Log.LogInfo(sb.ToString());
        }
    }
}
