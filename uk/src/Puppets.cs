using System.Collections.Generic;
using HarmonyLib;
using Newtonsoft.Json.Linq;
using UnityEngine;

namespace UKPassthrough
{
    /// <summary>
    /// Other players' V1s (round 34, online multiplayer; Others.java and server.Puppets in the Minecraft mod).
    /// <para>
    /// This V1's pose goes to Minecraft 20 times a second while it plays ({"t":"mypose","p":[feet],"b":[body],"br":[body's rotation],
    /// "c":[camera's rotation],"cl":[camera's rotation in the player],"dodge","air","slide","vx","vy","w":weapon slot,"alt",
    /// "j","s","pu","co","wc"}: places in Minecraft's blocks, rotations as Unity's euler angles, which mean the same in every player's
    /// ULTRAKILL; the last five count V1's jumps, shots, punches, coin tosses and weapon changes, from patches on PlayerAnimations), and
    /// Minecraft's server hands it to the other players near this one.
    /// </para>
    /// <para>
    /// Theirs come back ({"t":"others","o":[{"id":their entity in Minecraft,"name","dead",...their pose}, ...]}, 20 times a second) and
    /// each is drawn as V1's own body (the one ULTRAKILL animates for portals and third person: PlayerAnimations' object, copied without
    /// its scripts), its Animator set from the pose as PlayerAnimations sets V1's, its chest, head and gun arm turned to where that V1
    /// looks, holding that V1's weapon, and lit by Minecraft's light here. It glides between the poses that come. Minecraft doesn't draw
    /// those players itself while they're drawn here. A V1 that lies dead isn't drawn.
    /// </para>
    /// </summary>
    internal sealed class Puppets
    {
        /// <summary>Each pose this often (s): as often as Minecraft's server ticks.</summary>
        private const float SendEvery = 0.05f;
        /// <summary>A puppet further than this from where its pose puts it (units) jumps there instead of gliding.</summary>
        private const float SnapDistance = 16f;
        /// <summary>How quickly a puppet glides to its newest pose (per second; the poses come 20 times a second).</summary>
        private const float Follow = 18f;

        /// <summary>V1's jumps, shots, punches, coin tosses and weapon changes so far (patches below).</summary>
        private static int jumps, shots, punches, coins, changes;

        private readonly Link link;
        private readonly Dictionary<int, Puppet> puppets = new Dictionary<int, Puppet>();
        private readonly List<int> gone = new List<int>();
        private readonly HashSet<int> seen = new HashSet<int>();
        private float nextSend;
        /// <summary>The last "drawing" list sent, and when it goes again unchanged.</summary>
        private string drawingSent = "";
        private float nextDrawing;
        private Transform root;
        private GameObject inactive;

        public Puppets(Link link)
        {
            this.link = link;
        }

        /// <summary>How many other V1s are drawn now (for the debug probes).</summary>
        public int Count => this.puppets.Count;

        /// <summary>Every frame: this V1's pose to Minecraft while it plays, and the others glide on.</summary>
        public void Update(NewMovement player, bool playing, Color light)
        {
            if (playing && player != null && Time.unscaledTime >= this.nextSend)
            {
                this.nextSend = Time.unscaledTime + SendEvery;
                this.SendPose(player);
            }

            foreach (Puppet p in this.puppets.Values)
            {
                p.Glide(light);
            }
        }

        private void SendPose(NewMovement player)
        {
            PlayerAnimations body = MonoSingleton<PlayerAnimations>.Instance;
            CameraController cc = MonoSingleton<CameraController>.Instance;
            if (body == null || cc == null || !Coords.HasOrigin)
            {
                return;
            }

            Animator anim = body.GetComponent<Animator>();
            var m = new JObject { ["t"] = "mypose" };
            m["p"] = Blocks(Arena.Feet(player));
            m["b"] = Blocks(body.transform.position);
            m["br"] = Euler(body.transform.rotation);
            m["c"] = Euler(cc.transform.rotation);
            m["cl"] = Euler(cc.transform.localRotation);
            if (anim != null)
            {
                m["dodge"] = anim.GetBool("Dodging");
                m["air"] = anim.GetBool("InAir");
                m["slide"] = anim.GetBool("Sliding");
                m["vx"] = Round(anim.GetFloat("VelX"));
                m["vy"] = Round(anim.GetFloat("VelY"));
            }

            GunControl guns = MonoSingleton<GunControl>.Instance;
            m["w"] = guns != null && guns.currentWeapon != null ? guns.currentSlotIndex : 0;
            m["alt"] = guns != null && guns.currentWeapon != null && guns.currentWeapon.TryGetComponent(out WeaponIdentifier wid) && wid.alternateVersion;
            m["j"] = jumps;
            m["s"] = shots;
            m["pu"] = punches;
            m["co"] = coins;
            m["wc"] = changes;
            this.link.Send(m);
        }

        /// <summary>{"t":"others","o":[...]}: the other V1s near this player now. Ones missing from it are gone.</summary>
        public void OnOthers(JObject m)
        {
            if (!Coords.HasOrigin || !(m["o"] is JArray list))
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
                this.seen.Add(id);
                if (!this.puppets.TryGetValue(id, out Puppet p) || p == null || !p.Alive)
                {
                    p = this.Create(id, (string)o["name"]);
                    if (p == null)
                    {
                        continue;
                    }

                    this.puppets[id] = p;
                }

                p.Pose(o);
            }

            this.gone.Clear();
            foreach (KeyValuePair<int, Puppet> e in this.puppets)
            {
                if (!this.seen.Contains(e.Key))
                {
                    this.gone.Add(e.Key);
                }
            }

            foreach (int id in this.gone)
            {
                this.puppets[id]?.Destroy();
                this.puppets.Remove(id);
                Plugin.Log.LogInfo("puppets: player " + id + "'s V1 is gone");
            }

            this.SendDrawing();
        }

        /// <summary>
        /// {"t":"drawing","ids":[...]}: the players whose V1 is drawn here now (round 35), sent when it changes and once a second; Minecraft
        /// leaves out only those players' own bodies, so one whose V1 couldn't be drawn here is still seen, as Steve.
        /// </summary>
        private void SendDrawing()
        {
            var ids = new JArray();
            foreach (KeyValuePair<int, Puppet> e in this.puppets)
            {
                if (e.Value != null && e.Value.Alive)
                {
                    ids.Add(e.Key);
                }
            }

            string now = ids.ToString(Newtonsoft.Json.Formatting.None);
            if (now == this.drawingSent && Time.unscaledTime < this.nextDrawing)
            {
                return;
            }

            this.drawingSent = now;
            this.nextDrawing = Time.unscaledTime + 1f;
            this.link.Send(new JObject { ["t"] = "drawing", ["ids"] = ids });
        }

        /// <summary>A new world, or V1 left the Sandbox: nobody's drawn.</summary>
        public void Clear()
        {
            foreach (Puppet p in this.puppets.Values)
            {
                p?.Destroy();
            }

            this.puppets.Clear();
            if (this.drawingSent != "[]")
            {
                this.SendDrawing();
            }
        }

        /// <summary>A copy of V1's own animated body, without the scripts that make it this V1's, for another player.</summary>
        private Puppet Create(int id, string name)
        {
            PlayerAnimations template = MonoSingleton<PlayerAnimations>.Instance;
            if (template == null)
            {
                return null;
            }

            if (this.root == null)
            {
                this.root = new GameObject("UKPassthrough Puppets").transform;
            }

            if (this.inactive == null)
            {
                // copied under a switched-off object, so none of the copy's scripts wake up before they're taken off
                this.inactive = new GameObject("UKPassthrough Puppets (copying)");
                this.inactive.SetActive(false);
                this.inactive.transform.SetParent(this.root, false);
            }

            GameObject copy = Object.Instantiate(template.gameObject, this.inactive.transform);
            copy.name = "V1 of player " + id + " (" + name + ")";
            PlayerAnimations own = copy.GetComponent<PlayerAnimations>();
            var p = new Puppet
            {
                Id = id,
                Body = copy.transform,
                Anim = copy.GetComponent<Animator>(),
                Chest = Traverse.Create(own).Field("chest").GetValue<Transform>(),
                Head = Traverse.Create(own).Field("head").GetValue<Transform>(),
                RightArm = Traverse.Create(own).Field("rightArm").GetValue<Transform>(),
                LeftArm = Traverse.Create(own).Field("leftArm").GetValue<Transform>(),
                Weapons = Traverse.Create(own).Field("weapons").GetValue<GameObject[]>(),
                AltWeapons = Traverse.Create(own).Field("altweapons").GetValue<GameObject[]>(),
            };
            foreach (MonoBehaviour b in copy.GetComponentsInChildren<MonoBehaviour>(true))
            {
                // the gun's colours stay (GunColorGetter reads this player's own, as ULTRAKILL does for V1's body)
                if (b != null && !(b is GunColorGetter))
                {
                    Object.DestroyImmediate(b);
                }
            }

            SetLayer(copy, 0);
            copy.transform.localScale = template.transform.lossyScale;
            p.Renderers = copy.GetComponentsInChildren<Renderer>(true);
            copy.AddComponent<PuppetBones>().Puppet = p;
            copy.transform.SetParent(this.root, true);
            Plugin.Log.LogInfo("puppets: player " + id + " (" + name + ") is V1 here");
            return p;
        }

        private static void SetLayer(GameObject go, int layer)
        {
            go.layer = layer;
            foreach (Transform child in go.transform)
            {
                SetLayer(child.gameObject, layer);
            }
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

        private static Vector3 Vec(JToken t) => t is JArray a ? new Vector3((float)a[0], (float)a[1], (float)a[2]) : Vector3.zero;

        /// <summary>One other V1, as drawn here.</summary>
        private sealed class Puppet
        {
            private static readonly int ColorId = Shader.PropertyToID("_Color");
            private readonly MaterialPropertyBlock tint = new MaterialPropertyBlock();
            private Vector3 bodyAt;
            private Quaternion bodyRotation = Quaternion.identity;
            private bool placed;
            private bool dead;
            private int jumps = -1, shots = -1, punches = -1, coins = -1, changes = -1;
            private int weapon = -1;
            private bool alt;
            private float velX, velY, wantVelX, wantVelY;

            public int Id;
            public Transform Body;
            public Animator Anim;
            public Transform Chest, Head, RightArm, LeftArm;
            public GameObject[] Weapons, AltWeapons;
            public Renderer[] Renderers;
            /// <summary>Where that V1 looks (world) and its camera in its body (for the chest), as its pose says.</summary>
            public Quaternion Camera = Quaternion.identity;
            public Quaternion CameraLocal = Quaternion.identity;
            public bool BigWeapon;
            public float AimerWeight = 1f, AimerSpeed = 1f, LeftArmWeight;
            public bool Sliding;

            public bool Alive => this.Body != null;

            /// <summary>Its newest pose.</summary>
            public void Pose(JObject o)
            {
                if (this.Body == null)
                {
                    return;
                }

                Vector3 b = Vec(o["b"]);
                this.bodyAt = Coords.ToUnity(b.x, b.y, b.z);
                this.bodyRotation = Quaternion.Euler(Vec(o["br"]));
                this.Camera = Quaternion.Euler(Vec(o["c"]));
                this.CameraLocal = Quaternion.Euler(Vec(o["cl"]));
                this.dead = (bool?)o["dead"] ?? false;
                this.wantVelX = (float?)o["vx"] ?? 0f;
                this.wantVelY = (float?)o["vy"] ?? 0f;
                this.Sliding = (bool?)o["slide"] ?? false;
                if (this.Anim != null)
                {
                    this.Anim.SetBool("Dodging", (bool?)o["dodge"] ?? false);
                    this.Anim.SetBool("InAir", (bool?)o["air"] ?? false);
                    this.Anim.SetBool("Sliding", this.Sliding);
                }

                int w = (int?)o["w"] ?? 0;
                bool a = (bool?)o["alt"] ?? false;
                if (w != this.weapon || a != this.alt)
                {
                    this.weapon = w;
                    this.alt = a;
                    this.ShowWeapon();
                }

                this.Counted((int?)o["j"] ?? 0, ref this.jumps, () => this.Anim.SetTrigger("Jump"));
                this.Counted((int?)o["s"] ?? 0, ref this.shots, () =>
                {
                    this.Anim.SetTrigger("Shoot");
                    this.Anim.SetFloat("ShootSpeed", 1f);
                    this.AimerWeight = 0f;
                    this.AimerSpeed = 1f;
                });
                this.Counted((int?)o["pu"] ?? 0, ref this.punches, () =>
                {
                    this.Anim.SetTrigger("Punch");
                    this.Anim.SetFloat("PunchSpeed", 1f);
                    this.LeftArmWeight = 2f;
                });
                this.Counted((int?)o["co"] ?? 0, ref this.coins, () =>
                {
                    this.Anim.SetTrigger("CoinToss");
                    this.LeftArmWeight = 1f;
                });
                this.Counted((int?)o["wc"] ?? 0, ref this.changes, () =>
                {
                    this.Anim.SetTrigger("ChangeWeapon");
                    this.AimerWeight = 0f;
                });
                if (!this.placed)
                {
                    this.placed = true;
                    this.Body.SetPositionAndRotation(this.bodyAt, this.bodyRotation);
                }
            }

            /// <summary>A count from that V1 went up: what it did, once (the first pose only sets where the counts are).</summary>
            private void Counted(int now, ref int known, System.Action did)
            {
                if (known >= 0 && now > known && this.Anim != null)
                {
                    did();
                }

                known = now;
            }

            /// <summary>The weapon that V1 holds, as PlayerAnimations.UpdateWeapon shows it on V1's body.</summary>
            private void ShowWeapon()
            {
                int slot = this.weapon - 1;
                for (int i = 0; this.Weapons != null && i < this.Weapons.Length; i++)
                {
                    this.Weapons[i]?.SetActive(i == slot && !this.alt);
                    if (this.AltWeapons != null && i < this.AltWeapons.Length)
                    {
                        this.AltWeapons[i]?.SetActive(i == slot && this.alt);
                    }
                }

                this.BigWeapon = slot >= 2;
                this.Anim?.SetBool("BigWeapon", this.BigWeapon);
            }

            /// <summary>Every frame: towards its newest pose, lit by Minecraft's light here.</summary>
            public void Glide(Color light)
            {
                if (this.Body == null || !this.placed)
                {
                    return;
                }

                bool shown = !this.dead;
                if (this.Body.gameObject.activeSelf != shown)
                {
                    this.Body.gameObject.SetActive(shown);
                }

                float t = 1f - Mathf.Exp(-Follow * Time.deltaTime);
                if ((this.Body.position - this.bodyAt).sqrMagnitude > SnapDistance * SnapDistance)
                {
                    this.Body.SetPositionAndRotation(this.bodyAt, this.bodyRotation);
                }
                else
                {
                    this.Body.SetPositionAndRotation(Vector3.Lerp(this.Body.position, this.bodyAt, t), Quaternion.Slerp(this.Body.rotation, this.bodyRotation, t));
                }

                this.velX = Mathf.Lerp(this.velX, this.wantVelX, t);
                this.velY = Mathf.Lerp(this.velY, this.wantVelY, t);
                if (this.Anim != null)
                {
                    this.Anim.SetFloat("VelX", this.velX);
                    this.Anim.SetFloat("VelY", this.velY);
                }

                foreach (Renderer r in this.Renderers)
                {
                    if (r == null)
                    {
                        continue;
                    }

                    Material[] materials = r.sharedMaterials;
                    for (int i = 0; i < materials.Length; i++)
                    {
                        if (materials[i] != null && materials[i].HasProperty(ColorId))
                        {
                            r.GetPropertyBlock(this.tint, i);
                            this.tint.SetColor(ColorId, materials[i].GetColor(ColorId) * light);
                            r.SetPropertyBlock(this.tint, i);
                        }
                    }
                }
            }

            public void Destroy()
            {
                if (this.Body != null)
                {
                    Object.Destroy(this.Body.gameObject);
                }

                this.Body = null;
            }
        }

        /// <summary>
        /// After a puppet's Animator: its chest, head and gun arm turned to where that V1 looks, and the landing and punch layers fading,
        /// as PlayerAnimations.LateUpdate does for V1's own body.
        /// </summary>
        private sealed class PuppetBones : MonoBehaviour
        {
            public Puppet Puppet;

            private void LateUpdate()
            {
                Puppet p = this.Puppet;
                if (p == null || p.Anim == null || p.Chest == null || p.Head == null)
                {
                    return;
                }

                float layer = p.Anim.layerCount > 1 ? p.Anim.GetLayerWeight(1) : 0f;
                if (layer > 0f)
                {
                    p.Anim.SetLayerWeight(1, Mathf.MoveTowards(layer, 0f, Time.deltaTime * 3f));
                }

                if (p.LeftArmWeight > 0f && p.Anim.layerCount > 3)
                {
                    p.LeftArmWeight = Mathf.MoveTowards(p.LeftArmWeight, 0f, Time.deltaTime * 3f);
                    p.Anim.SetLayerWeight(3, p.LeftArmWeight);
                }

                Quaternion chest = p.Chest.rotation;
                Quaternion head = p.Head.rotation;
                p.Chest.localRotation *= p.CameraLocal;
                if (p.Sliding)
                {
                    // the body turned along the slide in the player (PlayerAnimations: its local rotation), the chest back towards the look
                    Quaternion inPlayer = Quaternion.Inverse(Quaternion.Euler(0f, p.Camera.eulerAngles.y, 0f)) * this.transform.rotation;
                    p.Chest.rotation = Quaternion.RotateTowards(p.Chest.rotation, Quaternion.Inverse(inPlayer), 45f);
                }

                p.Head.rotation = p.Camera;
                if (p.AimerWeight < 1f)
                {
                    p.AimerWeight = Mathf.MoveTowards(p.AimerWeight, 1f, Time.deltaTime * 5f * p.AimerSpeed);
                }

                if (p.RightArm != null)
                {
                    if (!p.BigWeapon)
                    {
                        this.Aim(p, p.RightArm);
                    }

                    if (p.RightArm.childCount > 0)
                    {
                        this.Aim(p, p.RightArm.GetChild(0));
                    }
                }

                if (p.LeftArmWeight > 0f)
                {
                    p.Chest.rotation = Quaternion.Lerp(p.Chest.rotation, chest, p.LeftArmWeight);
                    p.Head.rotation = Quaternion.Lerp(p.Head.rotation, head, p.LeftArmWeight);
                }
            }

            private void Aim(Puppet p, Transform aimer)
            {
                Quaternion before = aimer.rotation;
                aimer.rotation = p.Camera;
                aimer.Rotate(Vector3.right, 90f, Space.Self);
                aimer.Rotate(Vector3.up, 180f, Space.Self);
                if (p.AimerWeight < 1f)
                {
                    aimer.rotation = Quaternion.Lerp(before, aimer.rotation, p.AimerWeight);
                }
            }
        }

        /// <summary>V1 jumped, shot, punched, tossed a coin or changed weapons: counted, for the other players' copies of it.</summary>
        [HarmonyPatch(typeof(PlayerAnimations))]
        private static class Counts
        {
            [HarmonyPostfix]
            [HarmonyPatch(nameof(PlayerAnimations.Jump))]
            private static void Jump() => jumps++;

            [HarmonyPostfix]
            [HarmonyPatch(nameof(PlayerAnimations.Shoot))]
            private static void Shoot() => shots++;

            [HarmonyPostfix]
            [HarmonyPatch(nameof(PlayerAnimations.Punch))]
            private static void Punch() => punches++;

            [HarmonyPostfix]
            [HarmonyPatch(nameof(PlayerAnimations.CoinToss))]
            private static void CoinToss() => coins++;

            [HarmonyPostfix]
            [HarmonyPatch(nameof(PlayerAnimations.UpdateWeapon), typeof(GameObject))]
            private static void WeaponChange() => changes++;
        }
    }
}
