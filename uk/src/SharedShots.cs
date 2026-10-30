using System;
using System.Collections.Generic;
using Newtonsoft.Json;
using Newtonsoft.Json.Linq;
using UnityEngine;
using Object = UnityEngine.Object;

namespace UKPassthrough
{
    /// <summary>
    /// Shots and explosions between the players (round 35c, online multiplayer; server.ServerShots in the Minecraft mod).
    /// <para>
    /// While others are on the world (Minecraft says so: {"t":"fxshare","on":true}), this ULTRAKILL tells Minecraft what flies and goes off
    /// in it, V1's and its enemies' alike ({"t":"fx"}, at most 20 times a second), from patches on the Start of each kind
    /// (<see cref="Patches"/>):
    /// "n" the projectiles (Projectile: shotgun pellets and enemies' shots; Nail: nails and sawblades; Grenade: rockets and cores;
    /// Cannonball; Coin; Harpoon: the magnets and screwdrivers; Chainsaw), each as {"i":its id,"k":the prefab it was made from,"c":its
    /// kind,"e":[child indices, when it's a part of that prefab],"h":its object count,"p":[blocks],"r":[Unity's euler angles],"v":[Unity
    /// units a second],"t":[how fast that velocity turns, radians a second: a sawblade round a magnet],"w":[spin, radians a second],"g":1
    /// when it falls,"s":[scale]}, again only when it's off by more than a little from
    /// where that puts it (then without what it is: "i","p","r","v" and the rest), and in full every second; one that came and went
    /// between two messages (a shotgun's pellet) once afterwards, from where it started at the speed it went, "l" its life in seconds;
    /// "x" the ids of the ones that went; "b" the beams (RevolverBeam: the revolver's, the
    /// railcannon's, coins' ricochets, enemies') as {"k","c","e","h","a":[start],"b":[end],"r","wm":its width,"nm":1 without a muzzle
    /// flash}; and "e" the explosions as {"k","c","h","p","r","s","m":[each Explosion's size and speed]}. Minecraft's server passes
    /// them on to the players near this one, with who sent them ("o" the name, "f" the entity).
    /// </para>
    /// <para>
    /// Here the other players' come in the same way, and each is drawn as a copy of the same prefab (found by its kind and name among
    /// ULTRAKILL's loaded ones), made under a switched-off object as <see cref="Ghosts"/> makes enemies: every script taken off but a few
    /// that only change its look (<see cref="Keep"/>), with its colliders and bodies, so it can hit nothing. A projectile glides along its
    /// last record (gravity included) and eases into each new one; a beam fades as ULTRAKILL's own does; an explosion keeps its Explosion,
    /// made harmless before it starts, so it grows, flashes and shakes the camera as the owner's did but hurts nobody, pushes nothing
    /// and breaks no blocks (<see cref="Explosions"/> leaves harmless ones out). The damage was all done in its owner's ULTRAKILL.
    /// </para>
    /// </summary>
    internal sealed class SharedShots
    {
        /// <summary>Records go at most this often (s): as often as Minecraft's server ticks.</summary>
        private const float SendEvery = 0.05f;
        /// <summary>
        /// A projectile further than this (units) from where its last record puts it is sent again, plus this much for each unit a second it
        /// goes (a sawblade at 200 a second goes round a magnet less than a perfect circle: 1.4 units off is a blur there).
        /// </summary>
        private const float Drift = 0.4f;
        private const float DriftPerSpeed = 0.005f;
        /// <summary>...or turned this much more (degrees)...</summary>
        private const float Turn = 25f;
        /// <summary>A velocity that turned more than this (radians) between two looks bounced: it isn't turning.</summary>
        private const float MostTurn = 1.5f;
        /// <summary>...or after this long (s) anyway, so a copy that missed its end goes.</summary>
        private const float Heartbeat = 1f;
        /// <summary>A copy without a word for this long (s) goes.</summary>
        private const float ForgetAfter = 2.5f;
        /// <summary>At most this long (s) of gliding along a record.</summary>
        private const float MaxGuess = 2.5f;
        /// <summary>A copy further than this (units) from a new record jumps there instead of easing in.</summary>
        private const float SnapDistance = 8f;
        /// <summary>How quickly a copy eases into a new record (per second).</summary>
        private const float Smooth = 15f;
        /// <summary>A beam's copy thins this much a second, as RevolverBeam's own fade, and its muzzle light dims this much.</summary>
        private const float BeamFade = 1.5f;
        private const float BeamLightFade = 100f;
        /// <summary>An explosion's copy goes after this long (s) at the latest.</summary>
        private const float BoomLife = 10f;
        /// <summary>At most this many of this ULTRAKILL's projectiles are followed, this many records go in one message, and this many copies are drawn.</summary>
        private const int MostMovers = 400;
        private const int MostPerMessage = 120;
        private const int MostCopies = 300;

        /// <summary>The kinds that are shared, by the name that goes in "c".</summary>
        private static readonly Dictionary<string, Type> Kinds = new Dictionary<string, Type>
        {
            { nameof(Projectile), typeof(Projectile) },
            { nameof(Nail), typeof(Nail) },
            { nameof(Grenade), typeof(Grenade) },
            { nameof(Cannonball), typeof(Cannonball) },
            { nameof(Coin), typeof(Coin) },
            { nameof(Harpoon), typeof(Harpoon) },
            { nameof(Chainsaw), typeof(Chainsaw) },
            { nameof(RevolverBeam), typeof(RevolverBeam) },
            { nameof(Explosion), typeof(Explosion) },
        };

        /// <summary>The scripts a copy keeps: they only change how it looks (and Explosion, made harmless).</summary>
        private static readonly HashSet<Type> Keep = new HashSet<Type>
        {
            typeof(Explosion), typeof(RemoveOnTime), typeof(ScaleNFade), typeof(Spin), typeof(RandomRotation), typeof(Flicker), typeof(billboard),
            typeof(RandomPitch), typeof(AudioPitchSetter), typeof(ScaleTransform),
        };

        private readonly Link link;
        private readonly Dictionary<int, Mover> movers = new Dictionary<int, Mover>();
        private readonly List<int> gone = new List<int>();
        private readonly JArray beams = new JArray();
        private readonly JArray booms = new JArray();
        private readonly HashSet<int> boomRoots = new HashSet<int>();
        private readonly Dictionary<long, Copy> copies = new Dictionary<long, Copy>();
        private readonly List<long> lost = new List<long>();
        private readonly List<Fading> fading = new List<Fading>();
        private readonly Dictionary<string, GameObject> templates = new Dictionary<string, GameObject>();
        private readonly Dictionary<string, float> misses = new Dictionary<string, float>();
        private readonly HashSet<string> told = new HashSet<string>();
        /// <summary>For the debug probes: how many records went of each kind, and why ("new", "full", "drift", "turn", "size", "brief").</summary>
        private readonly SortedDictionary<string, int> why = new SortedDictionary<string, int>();
        private int boomFrame = -1;
        private int traced;
        private float nextSend;
        private bool sharing;
        private Transform root;
        private GameObject inactive;

        public SharedShots(Link link)
        {
            this.link = link;
        }

        /// <summary>Others are on the world: what flies and goes off here goes to Minecraft ({"t":"fxshare"}).</summary>
        public bool Sharing
        {
            get => this.sharing;
            set
            {
                if (value != this.sharing)
                {
                    Plugin.Log.LogInfo("shared shots: " + (value ? "others are on the world: this ULTRAKILL's shots and explosions go to them" : "nobody else is on: shots aren't shared"));
                }

                this.sharing = value;
                if (!value)
                {
                    this.Forget();
                }
            }
        }

        /// <summary>For the debug probes: what's followed and drawn now, and what went and came so far.</summary>
        public string Counts => this.movers.Count + " followed here, " + this.copies.Count + " others' projectiles and " + this.fading.Count + " beams drawn; so far "
            + this.SentRecords + " records, " + this.SentBeams + " beams and " + this.SentBooms + " explosions sent, " + this.DrawnCopies + " projectiles, " + this.DrawnBeams
            + " beams and " + this.DrawnBooms + " explosions of others drawn; records " + string.Join(", ", System.Linq.Enumerable.Select(this.why, w => w.Key + " " + w.Value));

        /// <summary>Development ({"t":"debug","what":"sharedshots","trace":1}): why projectiles' records went, in the log.</summary>
        public static bool Trace { get; set; }

        public int SentRecords { get; private set; }

        public int SentBeams { get; private set; }

        public int SentBooms { get; private set; }

        public int DrawnCopies { get; private set; }

        public int DrawnBeams { get; private set; }

        public int DrawnBooms { get; private set; }

        /// <summary>From the patches on each projectile kind's Start (<paramref name="kind"/> its class).</summary>
        public static void Spawned(Component c, string kind)
        {
            SharedShots s = Arena.Current?.SharedShots;
            if (s != null && s.sharing && c != null && !s.IsCopy(c.transform) && Coords.HasOrigin)
            {
                s.Follow(c, kind);
            }
        }

        /// <summary>From the patch on RevolverBeam.Start: its line is drawn by then (Shoot, or a coin's before it).</summary>
        public static void Beam(RevolverBeam beam)
        {
            SharedShots s = Arena.Current?.SharedShots;
            if (s == null || !s.sharing || beam == null || s.IsCopy(beam.transform) || !Coords.HasOrigin || s.beams.Count >= MostPerMessage)
            {
                return;
            }

            LineRenderer lr = beam.GetComponent<LineRenderer>();
            Transform made = CloneRoot(beam.transform, out JArray path);
            if (lr == null || made == null || lr.positionCount < 2)
            {
                return;
            }

            Vector3 a = lr.GetPosition(0), b = lr.GetPosition(lr.positionCount - 1);
            if (!lr.useWorldSpace)
            {
                a = beam.transform.TransformPoint(a);
                b = beam.transform.TransformPoint(b);
            }

            var o = new JObject { ["k"] = KeyOf(made), ["c"] = nameof(RevolverBeam), ["h"] = Parts(beam.transform), ["a"] = Blocks(a), ["b"] = Blocks(b), ["r"] = Euler(beam.transform.rotation), ["wm"] = Round(lr.widthMultiplier) };
            if (path != null)
            {
                o["e"] = path;
            }

            if (beam.noMuzzleflash)
            {
                o["nm"] = 1;
            }

            s.beams.Add(o);
        }

        /// <summary>
        /// From the patch on Explosion.Start (one for each Explosion in it: they go as one, from the first). Another player's copy instead
        /// has its sphere's trigger switched off again, which Start has just switched on: it touches nothing.
        /// </summary>
        public static void Exploded(Explosion e)
        {
            SharedShots s = Arena.Current?.SharedShots;
            if (s == null || e == null)
            {
                return;
            }

            if (s.IsCopy(e.transform))
            {
                if (e.TryGetComponent(out SphereCollider sphere))
                {
                    sphere.enabled = false;
                }

                return;
            }

            Transform made = CloneRoot(e.transform, out _);
            if (!s.sharing || made == null || !Coords.HasOrigin || s.booms.Count >= MostPerMessage)
            {
                return;
            }

            if (s.boomFrame != Time.frameCount)
            {
                s.boomFrame = Time.frameCount;
                s.boomRoots.Clear();
            }

            if (!s.boomRoots.Add(made.gameObject.GetInstanceID()))
            {
                return;
            }

            var sizes = new JArray();
            foreach (Explosion x in made.GetComponentsInChildren<Explosion>(true))
            {
                sizes.Add(Round(x.maxSize));
                sizes.Add(Round(x.speed));
            }

            s.booms.Add(new JObject { ["k"] = KeyOf(made), ["c"] = nameof(Explosion), ["h"] = Parts(made), ["p"] = Blocks(made.position), ["r"] = Euler(made.rotation), ["s"] = Vec3(made.lossyScale), ["m"] = sizes });
        }

        /// <summary>Every frame: this ULTRAKILL's to Minecraft, and the others' copies glide on and fade.</summary>
        public void Update()
        {
            this.Report();
            this.Draw();
        }

        /// <summary>A new world, or V1 left the Sandbox: nothing followed, nobody's copies drawn.</summary>
        public void Clear()
        {
            this.Forget();
            foreach (Copy c in this.copies.Values)
            {
                if (c.T != null)
                {
                    Object.Destroy(c.T.gameObject);
                }
            }

            this.copies.Clear();
            foreach (Fading f in this.fading)
            {
                if (f.Go != null)
                {
                    Object.Destroy(f.Go);
                }
            }

            this.fading.Clear();
        }

        /// <summary>The Sandbox went away, and the copies with it.</summary>
        public void Detach()
        {
            this.Forget();
            this.copies.Clear();
            this.fading.Clear();
            this.root = null;
            this.inactive = null;
        }

        /// <summary>{"t":"fx","o":the owner's name,"f":its entity,...}: another player's shots and explosions.</summary>
        public void OnFx(JObject m)
        {
            if (!Coords.HasOrigin)
            {
                return;
            }

            int owner = (int?)m["f"] ?? 0;
            string name = (string)m["o"] ?? "another player";
            if (m["x"] is JArray x)
            {
                foreach (JToken id in x)
                {
                    this.Remove(Key(owner, (int)id));
                }
            }

            if (m["n"] is JArray n)
            {
                foreach (JToken t in n)
                {
                    if (t is JObject o && o["i"] != null)
                    {
                        this.Move(owner, name, o);
                    }
                }
            }

            if (m["b"] is JArray b)
            {
                foreach (JToken t in b)
                {
                    if (t is JObject o)
                    {
                        this.DrawBeam(name, o);
                    }
                }
            }

            if (m["e"] is JArray e)
            {
                foreach (JToken t in e)
                {
                    if (t is JObject o)
                    {
                        this.DrawBoom(name, o);
                    }
                }
            }
        }

        private void Forget()
        {
            this.movers.Clear();
            this.beams.Clear();
            this.booms.Clear();
        }

        private bool IsCopy(Transform t) => this.root != null && t != null && t.root == this.root;

        private void Follow(Component c, string kind)
        {
            int id = c.gameObject.GetInstanceID();
            if (this.movers.Count >= MostMovers || this.movers.ContainsKey(id))
            {
                return;
            }

            Transform made = CloneRoot(c.transform, out JArray path);
            if (made == null)
            {
                return;
            }

            Transform t = c.transform;
            var v = new Mover { Id = id, T = t, Body = c.GetComponent<Rigidbody>(), Kind = kind, Key = KeyOf(made), Path = path, Parts = Parts(t), BornSize = t.lossyScale };
            v.BornAt = v.Seen = PlaceOf(v);
            v.BornRotation = RotationOf(v);
            v.BornTime = v.SeenTime = ClockOf(v);
            this.movers[id] = v;
        }

        private void Report()
        {
            if (!this.sharing || !Coords.HasOrigin)
            {
                this.Forget();
                return;
            }

            foreach (Mover v in this.movers.Values)
            {
                if (v.T == null)
                {
                    continue;
                }

                float now = ClockOf(v);
                v.Seen = PlaceOf(v);
                v.SeenTime = now;

                // a velocity for one without a body of its own (or a stuck one), from where it went
                if (now - v.SampleTime >= SendEvery)
                {
                    if (v.SampleTime > 0f && now > v.SampleTime)
                    {
                        v.Measured = (v.Seen - v.Sample) / (now - v.SampleTime);
                    }

                    v.Sample = v.Seen;
                    v.SampleTime = now;
                }

                // how fast its velocity turns: each physics step for one with a body (a sawblade round a magnet turns a radian in a few)
                bool body = v.Body != null && !v.Body.isKinematic;
                if (body ? now > v.TurnTime : now - v.TurnTime >= SendEvery)
                {
                    Vector3 velocity = VelocityOf(v);
                    v.Turning = v.TurnTime > 0f ? TurnOf(v.LastVelocity, velocity, now - v.TurnTime) : Vector3.zero;
                    v.LastVelocity = velocity;
                    v.TurnTime = now;
                }
            }

            if (Time.unscaledTime < this.nextSend)
            {
                return;
            }

            this.nextSend = Time.unscaledTime + SendEvery;
            var n = new JArray();
            var x = new JArray();
            this.gone.Clear();
            foreach (KeyValuePair<int, Mover> pair in this.movers)
            {
                Mover v = pair.Value;
                if (v.T == null || !v.T.gameObject.activeInHierarchy)
                {
                    this.gone.Add(pair.Key);
                    if (v.Sent)
                    {
                        x.Add(v.Id);
                    }
                    else if (v.SeenTime > v.BornTime && n.Count < MostPerMessage)
                    {
                        n.Add(this.Brief(v));
                    }

                    continue;
                }

                string reason = n.Count < MostPerMessage ? this.Due(v, ClockOf(v)) : null;
                if (reason != null)
                {
                    n.Add(this.Record(v, ClockOf(v), reason));
                }
            }

            foreach (int id in this.gone)
            {
                this.movers.Remove(id);
            }

            if (n.Count + x.Count + this.beams.Count + this.booms.Count == 0)
            {
                return;
            }

            var m = new JObject { ["t"] = "fx" };
            if (n.Count > 0)
            {
                m["n"] = n;
                this.SentRecords += n.Count;
            }

            if (x.Count > 0)
            {
                m["x"] = x;
            }

            if (this.beams.Count > 0)
            {
                m["b"] = new JArray(this.beams);
                this.SentBeams += this.beams.Count;
                this.beams.Clear();
            }

            if (this.booms.Count > 0)
            {
                m["e"] = new JArray(this.booms);
                this.SentBooms += this.booms.Count;
                this.booms.Clear();
            }

            foreach (JArray list in new[] { n, (JArray)m["b"], (JArray)m["e"] })
            {
                if (list == null)
                {
                    continue;
                }

                foreach (JToken t in list)
                {
                    string kind = (string)t["c"] + " " + (string)t["k"];
                    if (t["k"] != null && this.told.Add("sent " + kind))
                    {
                        Plugin.Log.LogInfo("shared shots: the first " + kind + " goes to the other players");
                    }
                }
            }

            this.link.Send(m);
        }

        /// <summary>
        /// Why a projectile's record goes now: "new" (it hasn't had one), "full" (it's been a second), "drift" or "turn" (it's off from where
        /// its last record puts it), "size"; null when it needn't.
        /// </summary>
        private string Due(Mover v, float now)
        {
            if (!v.Sent)
            {
                return "new";
            }

            if (Time.unscaledTime - v.SentAt >= Heartbeat)
            {
                return "full";
            }

            float dt = now - v.Time;
            float drift = Drift + DriftPerSpeed * v.Velocity.magnitude;
            if ((PlaceOf(v) - Along(v.At, v.Velocity, v.Turn, v.Gravity, dt)).sqrMagnitude > drift * drift)
            {
                if (Trace && this.traced++ % 4 == 0 && this.traced < 400)
                {
                    Plugin.Log.LogInfo("shared shots trace: " + v.Kind + " " + v.Id + " dt " + dt.ToString("0.000") + " at " + PlaceOf(v).ToString("0.00") + " guess " + Along(v.At, v.Velocity, v.Turn, v.Gravity, dt).ToString("0.00")
                        + " from " + v.At.ToString("0.00") + " v " + v.Velocity.ToString("0.0") + " turn " + v.Turn.ToString("0.00") + " g " + v.Gravity + " body " + (v.Body == null ? "none" : v.Body.isKinematic ? "kinematic" : "v " + v.Body.velocity.ToString("0.0"))
                        + " measured " + v.Measured.ToString("0.0") + " parent " + (v.T.parent != null ? v.T.parent.name : "none"));
                }

                return "drift";
            }

            if (Quaternion.Angle(Turned(v.Rotation, v.Spin, v.Turn, dt), RotationOf(v)) > Turn)
            {
                return "turn";
            }

            Vector3 size = v.T.lossyScale;
            return (size - v.Size).sqrMagnitude > 0.01f * Mathf.Max(v.Size.sqrMagnitude, 1e-4f) ? "size" : null;
        }

        /// <summary>One that came and went between two messages: from where it started, at the speed it went, for as long as it lived.</summary>
        private JObject Brief(Mover v)
        {
            float life = v.SeenTime - v.BornTime;
            this.Count(v.Kind, "brief");
            var o = new JObject
            {
                ["i"] = v.Id, ["k"] = v.Key, ["c"] = v.Kind, ["h"] = v.Parts, ["p"] = Blocks(v.BornAt), ["r"] = Euler(v.BornRotation), ["v"] = Vec3((v.Seen - v.BornAt) / life),
                ["s"] = Vec3(v.BornSize), ["l"] = Round(life),
            };
            if (v.Path != null)
            {
                o["e"] = v.Path;
            }

            return o;
        }

        private void Count(string kind, string reason)
        {
            string key = kind + " " + reason;
            this.why[key] = (this.why.TryGetValue(key, out int n) ? n : 0) + 1;
        }

        /// <summary>Its record: in full ("k" and the rest, for a player who hasn't a copy of it yet) when it's new or it's been a second, else just where it is.</summary>
        private JObject Record(Mover v, float now, string reason)
        {
            bool moving = v.Body != null && !v.Body.isKinematic;
            bool full = reason == "new" || reason == "full";
            this.Count(v.Kind, reason);
            v.Sent = true;
            v.At = PlaceOf(v);
            v.Velocity = VelocityOf(v);
            v.Turn = v.Turning;
            v.Gravity = moving && v.Body.useGravity;
            v.Rotation = RotationOf(v);
            v.Spin = moving ? v.Body.angularVelocity : Vector3.zero;
            v.Size = v.T.lossyScale;
            v.Time = now;
            v.SentAt = Time.unscaledTime;
            // where it is now, by its last step and how it moves: what the others draw it from as they hear of it
            var o = new JObject { ["i"] = v.Id, ["p"] = Blocks(Along(v.At, v.Velocity, v.Turn, v.Gravity, Time.time - now)), ["r"] = Euler(v.Rotation), ["v"] = Vec3(v.Velocity) };
            if (full)
            {
                o["k"] = v.Key;
                o["c"] = v.Kind;
                o["h"] = v.Parts;
                if (v.Path != null)
                {
                    o["e"] = v.Path;
                }
            }

            if (full || reason == "size")
            {
                o["s"] = Vec3(v.Size);
            }

            if (v.Gravity)
            {
                o["g"] = 1;
            }

            if (v.Turn.sqrMagnitude > 1e-6f)
            {
                o["t"] = Vec3(v.Turn);
            }

            if (v.Spin.sqrMagnitude > 1e-4f)
            {
                o["w"] = Vec3(v.Spin);
            }

            return o;
        }

        /// <summary>A projectile's record: its copy made if it's new, else eased into from where it's drawn.</summary>
        private void Move(int owner, string name, JObject o)
        {
            long key = Key(owner, (int)o["i"]);
            bool made = false;
            if (!this.copies.TryGetValue(key, out Copy c) || c.T == null)
            {
                this.copies.Remove(key);
                if (o["k"] == null)
                {
                    // where one is that this player has no copy of (it came near since): its full record comes within a second
                    return;
                }

                GameObject template = this.copies.Count < MostCopies ? this.Template((string)o["c"], (string)o["k"], o["e"] as JArray, (int?)o["h"] ?? 0, false) : null;
                if (template == null)
                {
                    return;
                }

                c = new Copy { T = this.Make(template, name + "'s " + (string)o["k"], Use.Projectile).transform };
                this.copies[key] = c;
                made = true;
                this.DrawnCopies++;
                this.Tell(name, (string)o["c"], (string)o["k"]);
            }

            Vector3 drawn = c.T.position;
            c.At = Unity(o["p"]);
            c.Velocity = Vec(o["v"]);
            c.Turn = Vec(o["t"]);
            c.Gravity = o["g"] != null;
            c.Rotation = Quaternion.Euler(Vec(o["r"]));
            c.Spin = Vec(o["w"]);
            c.Time = Time.time;
            c.HeardAt = Time.unscaledTime;
            c.Until = o["l"] != null ? Time.time + (float)o["l"] : -1f;
            if (o["s"] is JArray s && s.Count == 3)
            {
                c.T.localScale = Vec(s);
            }

            c.Offset = made ? Vector3.zero : drawn - c.At;
            if (c.Offset.sqrMagnitude > SnapDistance * SnapDistance)
            {
                c.Offset = Vector3.zero;
            }

            if (made)
            {
                c.T.SetPositionAndRotation(c.At, c.Rotation);
                c.T.SetParent(this.root, true);
            }
        }

        private void DrawBeam(string name, JObject o)
        {
            GameObject template = this.Template((string)o["c"], (string)o["k"], o["e"] as JArray, (int?)o["h"] ?? 0, false);
            if (template == null || this.fading.Count >= MostCopies)
            {
                return;
            }

            Vector3 a = Unity(o["a"]), b = Unity(o["b"]);
            Quaternion r = Quaternion.Euler(Vec(o["r"]));
            GameObject go = this.Make(template, name + "'s " + (string)o["k"], Use.Beam);
            go.transform.SetPositionAndRotation(a, r);
            LineRenderer lr = go.GetComponent<LineRenderer>();
            if (lr == null)
            {
                Object.Destroy(go);
                return;
            }

            // as RevolverBeam.FakeShoot draws one that hits nothing
            lr.positionCount = 2;
            lr.SetPosition(0, lr.useWorldSpace ? a : go.transform.InverseTransformPoint(a));
            lr.SetPosition(1, lr.useWorldSpace ? b : go.transform.InverseTransformPoint(b));
            lr.widthMultiplier = (float?)o["wm"] ?? lr.widthMultiplier;
            if (go.transform.childCount > 0)
            {
                Transform flash = go.transform.GetChild(0);
                if (o["nm"] != null)
                {
                    flash.gameObject.SetActive(false);
                }
                else
                {
                    flash.SetPositionAndRotation(a, r);
                }
            }

            go.transform.SetParent(this.root, true);
            this.fading.Add(new Fading { Go = go, Line = lr, Light = go.GetComponent<Light>() });
            this.DrawnBeams++;
            this.Tell(name, (string)o["c"], (string)o["k"]);
        }

        private void DrawBoom(string name, JObject o)
        {
            GameObject template = this.Template((string)o["c"], (string)o["k"], null, (int?)o["h"] ?? 0, true);
            if (template == null)
            {
                return;
            }

            GameObject go = this.Make(template, name + "'s " + (string)o["k"], Use.Explosion);
            go.transform.SetPositionAndRotation(Unity(o["p"]), Quaternion.Euler(Vec(o["r"])));
            if (o["s"] is JArray s && s.Count == 3)
            {
                go.transform.localScale = Vec(s);
            }

            JArray sizes = o["m"] as JArray;
            Explosion[] all = go.GetComponentsInChildren<Explosion>(true);
            for (int i = 0; i < all.Length; i++)
            {
                all[i].harmless = true;
                if (sizes != null && i * 2 + 1 < sizes.Count)
                {
                    all[i].maxSize = (float)sizes[i * 2];
                    all[i].speed = (float)sizes[i * 2 + 1];
                }
            }

            go.transform.SetParent(this.root, true);
            Object.Destroy(go, BoomLife);
            this.DrawnBooms++;
            this.Tell(name, (string)o["c"], (string)o["k"]);
        }

        /// <summary>Every frame: the others' projectiles along their records, their beams fading.</summary>
        private void Draw()
        {
            float now = Time.time;
            float ease = Mathf.Exp(-Smooth * Time.unscaledDeltaTime);
            this.lost.Clear();
            foreach (KeyValuePair<long, Copy> pair in this.copies)
            {
                Copy c = pair.Value;
                if (c.T == null || Time.unscaledTime - c.HeardAt > ForgetAfter || (c.Until >= 0f && now > c.Until))
                {
                    this.lost.Add(pair.Key);
                    continue;
                }

                float dt = Mathf.Clamp(now - c.Time, 0f, MaxGuess);
                c.Offset *= ease;
                c.T.SetPositionAndRotation(Along(c.At, c.Velocity, c.Turn, c.Gravity, dt) + c.Offset, Turned(c.Rotation, c.Spin, c.Turn, dt));
            }

            foreach (long key in this.lost)
            {
                this.Remove(key);
            }

            for (int i = this.fading.Count - 1; i >= 0; i--)
            {
                Fading f = this.fading[i];
                if (f.Go == null || f.Line == null)
                {
                    this.fading.RemoveAt(i);
                    continue;
                }

                f.Line.widthMultiplier -= Time.deltaTime * BeamFade;
                if (f.Light != null)
                {
                    f.Light.intensity -= Time.deltaTime * BeamLightFade;
                }

                if (f.Line.widthMultiplier <= 0f)
                {
                    Object.Destroy(f.Go);
                    this.fading.RemoveAt(i);
                }
            }
        }

        private void Remove(long key)
        {
            if (this.copies.TryGetValue(key, out Copy c) && c.T != null)
            {
                Object.Destroy(c.T.gameObject);
            }

            this.copies.Remove(key);
        }

        private void Tell(string name, string kind, string key)
        {
            if (this.told.Add("drawn " + kind + " " + key))
            {
                Plugin.Log.LogInfo("shared shots: " + name + "'s " + kind + " " + key + " is drawn here");
            }
        }

        /// <summary>
        /// The loaded prefab another player's was made from: one with a script of that kind, named so (the part of it at "e", or for an
        /// explosion the whole thing above its Explosion), with as many objects as theirs where there's a choice. Only prefabs, never
        /// something in the scene (another live projectile). Looked for again at most every 10 s when there's none.
        /// </summary>
        private GameObject Template(string kind, string key, JArray path, int parts, bool whole)
        {
            if (string.IsNullOrEmpty(key) || kind == null || !Kinds.TryGetValue(kind, out Type type))
            {
                return null;
            }

            string id = kind + "|" + key + "|" + (path != null ? path.ToString(Formatting.None) : "") + "|" + parts;
            if (this.templates.TryGetValue(id, out GameObject found) && found != null)
            {
                return found;
            }

            if (this.misses.TryGetValue(id, out float until) && Time.unscaledTime < until)
            {
                return null;
            }

            GameObject best = null;
            int bestScore = -1;
            foreach (Object o in Resources.FindObjectsOfTypeAll(type))
            {
                var c = o as Component;
                if (c == null || c.gameObject.scene.IsValid())
                {
                    continue;
                }

                GameObject pick = null;
                if (path != null)
                {
                    Transform top = c.transform;
                    for (int i = 0; i < path.Count && top != null; i++)
                    {
                        top = top.parent;
                    }

                    if (top != null && top.name == key && Descend(top, path) == c.transform)
                    {
                        pick = c.gameObject;
                    }
                }
                else if (whole)
                {
                    for (Transform t = c.transform; t != null; t = t.parent)
                    {
                        if (t.name == key)
                        {
                            pick = t.gameObject;
                            break;
                        }
                    }
                }
                else if (c.name == key)
                {
                    pick = c.gameObject;
                }

                if (pick == null)
                {
                    continue;
                }

                int score = (parts > 0 && Parts(pick.transform) == parts ? 2 : 0) + (pick.transform.parent == null ? 1 : 0);
                if (score > bestScore)
                {
                    best = pick;
                    bestScore = score;
                }
            }

            if (best == null)
            {
                this.misses[id] = Time.unscaledTime + 10f;
                if (this.told.Add("missing " + id))
                {
                    Plugin.Log.LogWarning("shared shots: no " + kind + " \"" + key + "\" is loaded here: another player's of that kind isn't drawn");
                }

                return null;
            }

            this.templates[id] = best;
            return best;
        }

        /// <summary>A copy of the prefab, still under the switched-off object (placed, then moved out to show), that can do nothing but look.</summary>
        private GameObject Make(GameObject template, string name, Use use)
        {
            if (this.root == null)
            {
                this.root = new GameObject("UKPassthrough Shared Shots").transform;
            }

            if (this.inactive == null)
            {
                // made under a switched-off object, so none of the copy's scripts wake up before they're taken off
                this.inactive = new GameObject("UKPassthrough Shared Shots (copying)");
                this.inactive.SetActive(false);
                this.inactive.transform.SetParent(this.root, false);
            }

            GameObject copy = Object.Instantiate(template, this.inactive.transform);
            copy.name = name;
            if (!copy.activeSelf)
            {
                copy.SetActive(true);
            }

            if (use == Use.Explosion)
            {
                // what ExplosionController does for the look (its fancier parts, unless the settings ask for simple ones), not lighting gasoline
                foreach (ExplosionController ec in copy.GetComponentsInChildren<ExplosionController>(true))
                {
                    string pref = ec.playerPref == "SimFir" ? "simpleFire" : ec.playerPref == "SimExp" ? "simpleExplosions" : ec.playerPref;
                    bool simple = ec.forceSimple || (!string.IsNullOrEmpty(pref) && MonoSingleton<PrefsManager>.Instance.GetBoolLocal(pref));
                    if (!simple && ec.toActivate != null)
                    {
                        foreach (GameObject g in ec.toActivate)
                        {
                            if (g != null)
                            {
                                g.SetActive(true);
                            }
                        }
                    }
                }
            }

            Strip(copy, use);
            foreach (Explosion e in copy.GetComponentsInChildren<Explosion>(true))
            {
                // one inside a projectile's too, should it have one
                e.harmless = true;
            }

            if (use == Use.Projectile)
            {
                // its turning comes in its records (a spin on a part of it stays)
                foreach (MonoBehaviour turner in new MonoBehaviour[] { copy.GetComponent<Spin>(), copy.GetComponent<RandomRotation>() })
                {
                    if (turner != null)
                    {
                        Object.DestroyImmediate(turner);
                    }
                }
            }

            return copy;
        }

        /// <summary>
        /// Every script but <see cref="Keep"/>'s (all of them, if one of those needs another), then what made it a thing in the world:
        /// joints, colliders (an Explosion's own sphere is kept, switched off: its script measures it), bodies. A projectile's lines go
        /// too (a chainsaw's chain: its script drew it); a beam's is what's drawn.
        /// </summary>
        private static void Strip(GameObject copy, Use use)
        {
            bool all = false;
            for (int pass = 0; pass < 6; pass++)
            {
                bool left = false;
                MonoBehaviour[] scripts = copy.GetComponentsInChildren<MonoBehaviour>(true);
                for (int i = scripts.Length - 1; i >= 0; i--)
                {
                    if (scripts[i] != null && (all || !Keep.Contains(scripts[i].GetType())))
                    {
                        Object.DestroyImmediate(scripts[i]);
                        left = true;
                    }
                }

                if (!left)
                {
                    break;
                }

                // a kept script that needs a script that isn't kept: nothing is
                all = pass >= 2;
            }

            foreach (Joint j in copy.GetComponentsInChildren<Joint>(true))
            {
                Object.DestroyImmediate(j);
            }

            foreach (Collider c in copy.GetComponentsInChildren<Collider>(true))
            {
                if (use == Use.Explosion && c is SphereCollider && c.GetComponent<Explosion>() != null)
                {
                    c.enabled = false;
                    continue;
                }

                Object.DestroyImmediate(c);
            }

            foreach (Rigidbody r in copy.GetComponentsInChildren<Rigidbody>(true))
            {
                Object.DestroyImmediate(r);
            }

            if (use == Use.Projectile)
            {
                foreach (LineRenderer l in copy.GetComponentsInChildren<LineRenderer>(true))
                {
                    l.enabled = false;
                }
            }
        }

        /// <summary>The object Instantiate made that <paramref name="t"/> is in (named "...(Clone)"), and the child indices from it down to <paramref name="t"/> (null if it's that one).</summary>
        private static Transform CloneRoot(Transform t, out JArray path)
        {
            path = null;
            var indices = new List<int>();
            for (Transform a = t; a != null; a = a.parent)
            {
                if (a.name.EndsWith("(Clone)", StringComparison.Ordinal))
                {
                    if (indices.Count > 0)
                    {
                        indices.Reverse();
                        path = new JArray(indices);
                    }

                    return a;
                }

                indices.Add(a.GetSiblingIndex());
            }

            return null;
        }

        /// <summary>The prefab's name: Instantiate's "(Clone)" taken off (each, for a copy of a copy).</summary>
        private static string KeyOf(Transform made)
        {
            string name = made.name;
            while (name.EndsWith("(Clone)", StringComparison.Ordinal))
            {
                name = name.Substring(0, name.Length - "(Clone)".Length).TrimEnd();
            }

            return name;
        }

        private static Transform Descend(Transform t, JArray path)
        {
            foreach (JToken i in path)
            {
                int index = (int)i;
                if (t == null || index < 0 || index >= t.childCount)
                {
                    return null;
                }

                t = t.GetChild(index);
            }

            return t;
        }

        /// <summary>How many objects it's made of, to tell apart prefabs of the same name.</summary>
        private static int Parts(Transform t) => t.GetComponentsInChildren<Transform>(true).Length;

        private static long Key(int owner, int id) => ((long)owner << 32) | (uint)id;

        /// <summary>Where one goes in <paramref name="dt"/> seconds: along its velocity, turning as it turned (round a circle), falling if it falls.</summary>
        private static Vector3 Along(Vector3 at, Vector3 velocity, Vector3 turn, bool gravity, float dt)
        {
            float w = turn.magnitude;
            if (w > 1e-3f)
            {
                Vector3 n = turn / w;
                Vector3 along = Vector3.Dot(velocity, n) * n;
                Vector3 across = velocity - along;
                at += along * dt + across * (Mathf.Sin(w * dt) / w) + Vector3.Cross(n, across) * ((1f - Mathf.Cos(w * dt)) / w);
            }
            else
            {
                at += velocity * dt;
            }

            return gravity ? at + 0.5f * dt * dt * Physics.gravity : at;
        }

        /// <summary>How it's turned in <paramref name="dt"/> seconds: by its body's spin, or else as its velocity turns (a nail faces where it flies).</summary>
        private static Quaternion Turned(Quaternion r, Vector3 spin, Vector3 turn, float dt)
        {
            Vector3 by = spin.sqrMagnitude > 1e-4f ? spin : turn;
            float speed = by.magnitude;
            return speed > 1e-3f ? Quaternion.AngleAxis(speed * dt * Mathf.Rad2Deg, by / speed) * r : r;
        }

        /// <summary>How fast a velocity turned from <paramref name="before"/> to <paramref name="now"/> (axis times radians a second); nothing for a bounce or a change of speed.</summary>
        private static Vector3 TurnOf(Vector3 before, Vector3 now, float dt)
        {
            float a = before.magnitude, b = now.magnitude;
            if (dt <= 0f || a < 1f || b < 1f || Mathf.Abs(a - b) > 0.25f * Mathf.Max(a, b))
            {
                return Vector3.zero;
            }

            Vector3 axis = Vector3.Cross(before, now);
            float angle = Mathf.Atan2(axis.magnitude / (a * b), Vector3.Dot(before, now) / (a * b));
            return angle < 1e-3f || angle > MostTurn ? Vector3.zero : axis.normalized * (angle / dt);
        }

        private static Vector3 VelocityOf(Mover v) => v.Body != null && !v.Body.isKinematic ? v.Body.velocity : v.Measured;

        /// <summary>
        /// Where one is, how it's turned, and the time that goes with them: its body's, as of the last physics step, for one with a body
        /// (between steps its object stays put, or trails behind; at 200 units a second a step is 4 units), else its object's now.
        /// </summary>
        private static Vector3 PlaceOf(Mover v) => v.Body != null ? v.Body.position : v.T.position;

        private static Quaternion RotationOf(Mover v) => v.Body != null ? v.Body.rotation : v.T.rotation;

        private static float ClockOf(Mover v) => v.Body != null ? Time.fixedTime : Time.time;

        private static JArray Blocks(Vector3 unity)
        {
            Coords.ToMinecraft(unity, out double x, out double y, out double z);
            return new JArray(Math.Round(x, 3), Math.Round(y, 3), Math.Round(z, 3));
        }

        private static JArray Euler(Quaternion q)
        {
            Vector3 e = q.eulerAngles;
            return new JArray(Math.Round(e.x, 1), Math.Round(e.y, 1), Math.Round(e.z, 1));
        }

        private static JArray Vec3(Vector3 v) => new JArray(Math.Round(v.x, 3), Math.Round(v.y, 3), Math.Round(v.z, 3));

        private static double Round(float v) => Math.Round(v, 3);

        private static Vector3 Vec(JToken t) => t is JArray a && a.Count == 3 ? new Vector3((float)a[0], (float)a[1], (float)a[2]) : Vector3.zero;

        private static Vector3 Unity(JToken t)
        {
            Vector3 b = Vec(t);
            return Coords.ToUnity(b.x, b.y, b.z);
        }

        private enum Use
        {
            Projectile,
            Beam,
            Explosion,
        }

        /// <summary>One of this ULTRAKILL's projectiles, as its last record said.</summary>
        private sealed class Mover
        {
            public int Id;
            public Transform T;
            public Rigidbody Body;
            public string Kind;
            public string Key;
            public JArray Path;
            public int Parts;
            public bool Sent;
            public Vector3 At;
            public Vector3 Velocity;
            public Vector3 Turn;
            public bool Gravity;
            public Quaternion Rotation;
            public Vector3 Spin;
            public Vector3 Size;
            /// <summary>Game time of its last record (its body's, <see cref="ClockOf"/>), and the real time it went.</summary>
            public float Time;
            public float SentAt;
            public Vector3 Sample;
            public float SampleTime;
            public Vector3 Measured;
            /// <summary>Its velocity at the last look and when (its clock), and how fast it's turning now.</summary>
            public Vector3 LastVelocity;
            public float TurnTime;
            public Vector3 Turning;
            /// <summary>Where it started and when (game time), and where it was last seen: for one that went before its first record.</summary>
            public Vector3 BornAt;
            public Quaternion BornRotation;
            public Vector3 BornSize;
            public float BornTime;
            public Vector3 Seen;
            public float SeenTime;
        }

        /// <summary>Another player's projectile, drawn here.</summary>
        private sealed class Copy
        {
            public Transform T;
            public Vector3 At;
            public Vector3 Velocity;
            public Vector3 Turn;
            public bool Gravity;
            public Quaternion Rotation;
            public Vector3 Spin;
            /// <summary>Game time its newest record came, and the real time.</summary>
            public float Time;
            public float HeardAt;
            /// <summary>Where it's drawn less where its record puts it: eased away.</summary>
            public Vector3 Offset;
            /// <summary>Game time a brief one ("l") goes, or -1.</summary>
            public float Until = -1f;
        }

        /// <summary>Another player's beam, fading.</summary>
        private sealed class Fading
        {
            public GameObject Go;
            public LineRenderer Line;
            public Light Light;
        }
    }
}
