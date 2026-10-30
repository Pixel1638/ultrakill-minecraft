using System.Collections.Generic;
using Newtonsoft.Json.Linq;
using Sandbox;
using UnityEngine;
using UnityEngine.AI;

namespace UKPassthrough
{
    /// <summary>
    /// Other players' ULTRAKILL enemies (round 35, online multiplayer; server.ServerUkEnemies in the Minecraft mod).
    /// <para>
    /// Each player's ULTRAKILL sends how its enemies look with their place and size ({"t":"ukenemies",...,"look":[...]}, <see cref="Look"/>:
    /// which of the Sandbox's spawnables it is, where its root and its EnemyIdentifier's object are, and each of its Animators' layers and
    /// parameters). Minecraft's server hands the ones near each other player to that player ({"t":"ghosts","g":[{"id":the enemy's entity
    /// in Minecraft,...the look}, ...]}, 20 times a second), and here each is drawn as a copy of the same spawnable, made as
    /// <see cref="Puppets"/> makes V1's: copied under a switched-off object, every script taken off (and the colliders, bodies, agents and
    /// sounds with them), its Animators set from the look (parameters, then each layer's state and time when it's off by more than a
    /// little; animation events off), gliding between the looks that come, and lit by Minecraft's light where it is
    /// (<see cref="EnemyLight"/>). It does nothing by itself: its owner's ULTRAKILL plays it.
    /// </para>
    /// <para>
    /// V1's weapons hit it through its entity's stand-in (<see cref="Mobs"/>, flag 16: an invisible box at its place and size, without a
    /// depth box), whose hits go to Minecraft as for a mob, and on from there to the owner's ULTRAKILL as damage on the real enemy
    /// (<see cref="Infighting.OnHurt"/>); a kill comes back as "ghostkill" (<see cref="Mobs.OnGhostKill"/>). One that dies there bursts
    /// into gore here and goes.
    /// </para>
    /// </summary>
    internal sealed class Ghosts
    {
        /// <summary>A copy further than this from where its look puts it (units) jumps there instead of gliding.</summary>
        private const float SnapDistance = 16f;
        /// <summary>How quickly a copy glides to its newest look (per second; the looks come 20 times a second).</summary>
        private const float Follow = 18f;
        /// <summary>At most this many of an enemy's Animators go, each with at most this many layers and parameters.</summary>
        private const int MostAnimators = 4;
        private const int MostLayers = 4;
        private const int MostParameters = 48;
        /// <summary>A layer's time this far (of its length) off the owner's is set again; less is left to run.</summary>
        private const float Drift = 0.12f;

        private static Dictionary<string, SpawnableObject> spawnables;

        private readonly Mobs mobs;
        private readonly Dictionary<int, Ghost> ghosts = new Dictionary<int, Ghost>();
        private readonly HashSet<int> seen = new HashSet<int>();
        private readonly List<int> gone = new List<int>();
        private readonly HashSet<string> missing = new HashSet<string>();
        private Transform root;
        private GameObject inactive;

        public Ghosts(Mobs mobs)
        {
            this.mobs = mobs;
        }

        /// <summary>How many other players' enemies are drawn now (for the debug probes).</summary>
        public int Count => this.ghosts.Count;

        /// <summary>
        /// The look of one of this ULTRAKILL's enemies, for the other players: {"id","k":its spawnable's identifier,"p":[its root, blocks],
        /// "r":[root's rotation],"s":[root's scale],"e":[child indices to its EnemyIdentifier's object],"ep":[that object's place],
        /// "er":[its rotation],"hp":health,"a":[{"sp":speed,"l":[state hash, time, weight, ...],"v":[parameters]}, ...],"dead"}. Null for one that isn't
        /// the Sandbox's (another enemy spawned it): the others have no way to make it.
        /// </summary>
        public static JObject Look(int id, EnemyIdentifier eid, bool dead)
        {
            EnemySpawnableInstance spawned = eid != null ? eid.GetComponentInParent<EnemySpawnableInstance>() : null;
            if (spawned == null || spawned.sourceObject == null || string.IsNullOrEmpty(spawned.sourceObject.identifier) || !Coords.HasOrigin)
            {
                return null;
            }

            Transform root = spawned.transform;
            var o = new JObject { ["id"] = id, ["k"] = spawned.sourceObject.identifier, ["p"] = Blocks(root.position), ["r"] = Euler(root.rotation) };
            Vector3 s = root.lossyScale;
            o["s"] = new JArray(Round(s.x), Round(s.y), Round(s.z));
            if (eid.transform != root)
            {
                var path = new JArray();
                for (Transform t = eid.transform; t != null && t != root; t = t.parent)
                {
                    path.AddFirst(t.GetSiblingIndex());
                }

                o["e"] = path;
                o["ep"] = Blocks(eid.transform.position);
                o["er"] = Euler(eid.transform.rotation);
            }

            if (dead)
            {
                o["dead"] = true;
                return o;
            }

            // its health, for a player it may be handed to (round 36, Infighting.OnAdopt)
            o["hp"] = Round(eid.health);
            var animators = new JArray();
            Animator[] all = root.GetComponentsInChildren<Animator>(true);
            for (int i = 0; i < all.Length && i < MostAnimators; i++)
            {
                animators.Add(State(all[i]));
            }

            o["a"] = animators;
            return o;
        }

        /// <summary>An Animator's speed, each layer's state, time and weight, and its parameters' values (triggers left out).</summary>
        private static JObject State(Animator anim)
        {
            var a = new JObject();
            if (anim == null || !anim.isActiveAndEnabled || anim.runtimeAnimatorController == null || !anim.isInitialized)
            {
                a["off"] = true;
                return a;
            }

            a["sp"] = Round(anim.speed);
            var layers = new JArray();
            for (int l = 0; l < anim.layerCount && l < MostLayers; l++)
            {
                AnimatorStateInfo info = anim.GetCurrentAnimatorStateInfo(l);
                float t = info.loop ? Mathf.Repeat(info.normalizedTime, 1f) : Mathf.Min(info.normalizedTime, 1f);
                layers.Add(info.fullPathHash);
                layers.Add(Round(t));
                layers.Add(Round(l == 0 ? 1f : anim.GetLayerWeight(l)));
            }

            a["l"] = layers;
            var values = new JArray();
            AnimatorControllerParameter[] ps = anim.parameters;
            for (int i = 0; i < ps.Length && i < MostParameters; i++)
            {
                switch (ps[i].type)
                {
                    case AnimatorControllerParameterType.Float:
                        values.Add(Round(anim.GetFloat(ps[i].nameHash)));
                        break;
                    case AnimatorControllerParameterType.Int:
                        values.Add(anim.GetInteger(ps[i].nameHash));
                        break;
                    case AnimatorControllerParameterType.Bool:
                        values.Add(anim.GetBool(ps[i].nameHash) ? 1 : 0);
                        break;
                    default:
                        values.Add(0);
                        break;
                }
            }

            a["v"] = values;
            return a;
        }

        /// <summary>{"t":"ghosts","g":[...]}: the other players' enemies near this player now. Ones missing from it are gone.</summary>
        public void OnGhosts(JObject m)
        {
            if (!Coords.HasOrigin || !(m["g"] is JArray list))
            {
                this.Clear();
                return;
            }

            this.seen.Clear();
            foreach (JToken t in list)
            {
                if (!(t is JObject o) || o["id"] == null)
                {
                    continue;
                }

                int id = (int)o["id"];
                string key = (string)o["k"];
                this.seen.Add(id);
                if (!this.ghosts.TryGetValue(id, out Ghost g) || g == null || !g.Alive || g.Key != key)
                {
                    g?.Destroy();
                    g = (bool?)o["dead"] == true ? null : this.Create(id, key, (string)o["o"]);
                    if (g == null)
                    {
                        this.ghosts.Remove(id);
                        continue;
                    }

                    this.ghosts[id] = g;
                }

                if (g.Look(o))
                {
                    this.Died(g);
                }
            }

            this.gone.Clear();
            foreach (KeyValuePair<int, Ghost> e in this.ghosts)
            {
                if (!this.seen.Contains(e.Key))
                {
                    this.gone.Add(e.Key);
                }
            }

            foreach (int id in this.gone)
            {
                this.ghosts[id]?.Destroy();
                this.ghosts.Remove(id);
            }
        }

        /// <summary>Every frame: the copies glide on.</summary>
        public void Update()
        {
            foreach (Ghost g in this.ghosts.Values)
            {
                g?.Glide();
            }
        }

        /// <summary>A new world, or V1 left the Sandbox: nobody's enemies are drawn.</summary>
        public void Clear()
        {
            foreach (Ghost g in this.ghosts.Values)
            {
                g?.Destroy();
            }

            this.ghosts.Clear();
        }

        /// <summary>The Sandbox went away, and the copies with it.</summary>
        public void Detach()
        {
            this.ghosts.Clear();
            this.root = null;
            this.inactive = null;
        }

        /// <summary>It died in its owner's ULTRAKILL: a burst of gore where it was, and it's no longer drawn.</summary>
        private void Died(Ghost g)
        {
            Vector3 at = g.Centre;
            StandIn s = this.mobs.Get(g.Id);
            BloodsplatterManager bsm = MonoSingleton<BloodsplatterManager>.Instance;
            GameObject gore = bsm != null ? bsm.GetGore(GoreType.Splatter, s != null ? s.Eid : null) : null;
            if (gore != null)
            {
                gore.transform.position = at;
                if (gore.TryGetComponent(out Bloodsplatter splatter))
                {
                    splatter.GetReady();
                }
            }

            g.Hide();
            Plugin.Log.LogInfo("ghosts: another player's " + g.Key + " (" + g.Id + ") died there: gore here");
        }

        private Ghost Create(int id, string key, string owner)
        {
            SpawnableObject source = Find(key);
            if (source == null || source.gameObject == null)
            {
                if (this.missing.Add(key ?? ""))
                {
                    Plugin.Log.LogWarning("ghosts: no spawnable \"" + key + "\" here: another player's enemy of that kind can't be drawn");
                }

                return null;
            }

            if (this.root == null)
            {
                this.root = new GameObject("UKPassthrough Ghosts").transform;
            }

            if (this.inactive == null)
            {
                // copied under a switched-off object, so none of the copy's scripts wake up before they're taken off
                this.inactive = new GameObject("UKPassthrough Ghosts (copying)");
                this.inactive.SetActive(false);
                this.inactive.transform.SetParent(this.root, false);
            }

            GameObject copy = Object.Instantiate(source.gameObject, this.inactive.transform);
            copy.name = "enemy " + id + " of " + owner + " (" + key + ")";
            Strip(copy);
            Animator[] animators = copy.GetComponentsInChildren<Animator>(true);
            foreach (Animator a in animators)
            {
                // its owner's Animator fires the events; here they'd find no scripts
                a.fireEvents = false;
                a.applyRootMotion = false;
                a.cullingMode = AnimatorCullingMode.AlwaysAnimate;
            }

            copy.transform.SetParent(this.root, true);
            EnemyLight.Extra.Add(copy.transform);
            Plugin.Log.LogInfo("ghosts: " + owner + "'s " + key + " (entity " + id + ") is drawn here, " + animators.Length + " animators");
            return new Ghost(id, key, copy.transform, animators);
        }

        /// <summary>The copy's scripts, then the parts that made it a thing in the world rather than a look: joints, colliders, bodies, agents, sounds.</summary>
        private static void Strip(GameObject copy)
        {
            // several passes, latest first: a script another one requires goes after it
            for (int pass = 0; pass < 4; pass++)
            {
                MonoBehaviour[] scripts = copy.GetComponentsInChildren<MonoBehaviour>(true);
                if (scripts.Length == 0)
                {
                    break;
                }

                for (int i = scripts.Length - 1; i >= 0; i--)
                {
                    if (scripts[i] != null)
                    {
                        Object.DestroyImmediate(scripts[i]);
                    }
                }
            }

            foreach (Joint j in copy.GetComponentsInChildren<Joint>(true))
            {
                Object.DestroyImmediate(j);
            }

            foreach (Collider c in copy.GetComponentsInChildren<Collider>(true))
            {
                Object.DestroyImmediate(c);
            }

            foreach (Rigidbody r in copy.GetComponentsInChildren<Rigidbody>(true))
            {
                Object.DestroyImmediate(r);
            }

            foreach (NavMeshAgent a in copy.GetComponentsInChildren<NavMeshAgent>(true))
            {
                Object.DestroyImmediate(a);
            }

            foreach (NavMeshObstacle o in copy.GetComponentsInChildren<NavMeshObstacle>(true))
            {
                Object.DestroyImmediate(o);
            }

            foreach (AudioSource s in copy.GetComponentsInChildren<AudioSource>(true))
            {
                Object.DestroyImmediate(s);
            }
        }

        /// <summary>The Sandbox's spawnable with that identifier, from every spawnable list loaded (also for an enemy handed here: <see cref="Infighting.OnAdopt"/>).</summary>
        public static SpawnableObject Find(string key)
        {
            if (string.IsNullOrEmpty(key))
            {
                return null;
            }

            if (spawnables == null || !spawnables.ContainsKey(key))
            {
                spawnables = new Dictionary<string, SpawnableObject>();
                foreach (SpawnableObjectsDatabase db in Resources.FindObjectsOfTypeAll<SpawnableObjectsDatabase>())
                {
                    foreach (SpawnableObject[] list in new[] { db.enemies, db.objects, db.sandboxObjects, db.specialSandbox, db.debug })
                    {
                        if (list == null)
                        {
                            continue;
                        }

                        foreach (SpawnableObject so in list)
                        {
                            if (so != null && !string.IsNullOrEmpty(so.identifier) && !spawnables.ContainsKey(so.identifier))
                            {
                                spawnables[so.identifier] = so;
                            }
                        }
                    }
                }
            }

            return spawnables.TryGetValue(key, out SpawnableObject found) ? found : null;
        }

        private static JArray Blocks(Vector3 unity)
        {
            Coords.ToMinecraft(unity, out double x, out double y, out double z);
            return new JArray(Round(x), Round(y), Round(z));
        }

        private static JArray Euler(Quaternion q)
        {
            Vector3 e = q.eulerAngles;
            return new JArray(Round(e.x), Round(e.y), Round(e.z));
        }

        private static double Round(double v) => System.Math.Round(v, 3);

        private static Vector3 Vec(JToken t) => t is JArray a && a.Count == 3 ? new Vector3((float)a[0], (float)a[1], (float)a[2]) : Vector3.zero;

        private static Vector3 Unity(JToken t)
        {
            Vector3 b = Vec(t);
            return Coords.ToUnity(b.x, b.y, b.z);
        }

        /// <summary>One other player's enemy, as drawn here.</summary>
        private sealed class Ghost
        {
            private readonly Transform body;
            private readonly Animator[] animators;
            private readonly AnimatorControllerParameter[][] parameters;
            private Transform part;
            private bool placed;
            private bool dead;
            private Vector3 at;
            private Quaternion rotation = Quaternion.identity;
            private Vector3 partAt;
            private Quaternion partRotation = Quaternion.identity;

            public Ghost(int id, string key, Transform body, Animator[] animators)
            {
                this.Id = id;
                this.Key = key;
                this.body = body;
                this.animators = animators;
                this.parameters = new AnimatorControllerParameter[animators.Length][];
            }

            public int Id { get; }

            public string Key { get; }

            public bool Alive => this.body != null;

            /// <summary>The middle of what's drawn (its renderers' bounds), or its root.</summary>
            public Vector3 Centre
            {
                get
                {
                    bool any = false;
                    var b = new Bounds();
                    foreach (Renderer r in this.body.GetComponentsInChildren<Renderer>())
                    {
                        if (!any)
                        {
                            b = r.bounds;
                            any = true;
                        }
                        else
                        {
                            b.Encapsulate(r.bounds);
                        }
                    }

                    return any ? b.center : this.body.position;
                }
            }

            /// <summary>Its newest look; true the first time it says the enemy died.</summary>
            public bool Look(JObject o)
            {
                if (this.body == null)
                {
                    return false;
                }

                this.at = Unity(o["p"]);
                this.rotation = Quaternion.Euler(Vec(o["r"]));
                if (o["s"] is JArray s && s.Count == 3)
                {
                    this.body.localScale = new Vector3((float)s[0], (float)s[1], (float)s[2]);
                }

                if (o["e"] is JArray path && this.part == null)
                {
                    Transform t = this.body;
                    foreach (JToken i in path)
                    {
                        int index = (int)i;
                        t = t != null && index >= 0 && index < t.childCount ? t.GetChild(index) : null;
                    }

                    this.part = t != this.body ? t : null;
                }

                if (this.part != null && o["ep"] != null)
                {
                    this.partAt = Unity(o["ep"]);
                    this.partRotation = Quaternion.Euler(Vec(o["er"]));
                }

                if (!this.placed)
                {
                    this.placed = true;
                    this.body.SetPositionAndRotation(this.at, this.rotation);
                    if (this.part != null)
                    {
                        this.part.SetPositionAndRotation(this.partAt, this.partRotation);
                    }
                }

                if ((bool?)o["dead"] == true)
                {
                    bool first = !this.dead;
                    this.dead = true;
                    return first;
                }

                if (o["a"] is JArray a)
                {
                    for (int i = 0; i < a.Count && i < this.animators.Length; i++)
                    {
                        this.Animate(i, a[i] as JObject);
                    }
                }

                return false;
            }

            /// <summary>One Animator as its owner's: parameters first (so its own transitions go the same way), then any layer that's off.</summary>
            private void Animate(int i, JObject a)
            {
                Animator anim = this.animators[i];
                if (anim == null || a == null || (bool?)a["off"] == true || !anim.isActiveAndEnabled || anim.runtimeAnimatorController == null)
                {
                    return;
                }

                anim.speed = (float?)a["sp"] ?? 1f;
                if (a["v"] is JArray v)
                {
                    AnimatorControllerParameter[] ps = this.parameters[i] ?? (this.parameters[i] = anim.parameters);
                    for (int p = 0; p < v.Count && p < ps.Length; p++)
                    {
                        switch (ps[p].type)
                        {
                            case AnimatorControllerParameterType.Float:
                                anim.SetFloat(ps[p].nameHash, (float)v[p]);
                                break;
                            case AnimatorControllerParameterType.Int:
                                anim.SetInteger(ps[p].nameHash, (int)v[p]);
                                break;
                            case AnimatorControllerParameterType.Bool:
                                anim.SetBool(ps[p].nameHash, (int)v[p] != 0);
                                break;
                        }
                    }
                }

                if (!(a["l"] is JArray l))
                {
                    return;
                }

                for (int layer = 0; layer * 3 + 2 < l.Count && layer < anim.layerCount; layer++)
                {
                    int hash = (int)l[layer * 3];
                    float time = (float)l[layer * 3 + 1];
                    if (layer > 0)
                    {
                        anim.SetLayerWeight(layer, (float)l[layer * 3 + 2]);
                    }

                    AnimatorStateInfo info = anim.GetCurrentAnimatorStateInfo(layer);
                    float now = info.loop ? Mathf.Repeat(info.normalizedTime, 1f) : Mathf.Min(info.normalizedTime, 1f);
                    float off = Mathf.Abs(Mathf.Repeat(now - time + 0.5f, 1f) - 0.5f);
                    if ((info.fullPathHash != hash || off > Drift) && anim.HasState(layer, hash))
                    {
                        anim.Play(hash, layer, time);
                    }
                }
            }

            /// <summary>Every frame: towards its newest look.</summary>
            public void Glide()
            {
                if (this.body == null || !this.placed || this.dead)
                {
                    return;
                }

                float t = 1f - Mathf.Exp(-Follow * Time.deltaTime);
                if ((this.body.position - this.at).sqrMagnitude > SnapDistance * SnapDistance)
                {
                    this.body.SetPositionAndRotation(this.at, this.rotation);
                }
                else
                {
                    this.body.SetPositionAndRotation(Vector3.Lerp(this.body.position, this.at, t), Quaternion.Slerp(this.body.rotation, this.rotation, t));
                }

                if (this.part != null)
                {
                    if ((this.part.position - this.partAt).sqrMagnitude > SnapDistance * SnapDistance)
                    {
                        this.part.SetPositionAndRotation(this.partAt, this.partRotation);
                    }
                    else
                    {
                        this.part.SetPositionAndRotation(Vector3.Lerp(this.part.position, this.partAt, t), Quaternion.Slerp(this.part.rotation, this.partRotation, t));
                    }
                }
            }

            /// <summary>Not drawn any more (it died there); gone when the list stops naming it.</summary>
            public void Hide()
            {
                if (this.body != null)
                {
                    this.body.gameObject.SetActive(false);
                }
            }

            public void Destroy()
            {
                if (this.body != null)
                {
                    EnemyLight.Extra.Remove(this.body);
                    Object.Destroy(this.body.gameObject);
                }
            }
        }
    }
}
