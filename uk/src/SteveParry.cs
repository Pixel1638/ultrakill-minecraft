using HarmonyLib;
using UnityEngine;

namespace UKPassthrough
{
    /// <summary>
    /// Steve's parry (round 37, the user's request: "steve should be able to parry ultrakill enemy attacks and projectiles just with a left
    /// click punch with any item in minecraft"). While V1 mode is off, V1 waits unseen at Steve's feet looking where he looks
    /// (<see cref="Arena"/>), so each of Steve's left clicks ({"t":"steveparry"} from Minecraft) is a Feedbacker punch of that V1's, as
    /// ULTRAKILL's own: it parries a projectile in reach (the enemies' and Minecraft's, <see cref="Shots"/>) and an enemy's melee while
    /// the enemy can be parried, with ULTRAKILL's parry flash, sound and impact frame. Only that: Steve's own swing does the hitting in
    /// Minecraft, so while the punch is out it deals no damage, hits no Minecraft mob and digs no block (<see cref="Patches"/>), and the
    /// punch's own whoosh is left out. A parry heals Steve ({"t":"steveparried"}).
    /// <para>
    /// Round 38 (the user: "when steve punches like the ground or something it still makes the ultrakill punching noise"): the punch
    /// doesn't see walls or floors while it's Steve's (its environment mask is empty: no thud, dust or shake on the ground), and it lands
    /// on an enemy without the punch's heavy hit, hitstop and shake (<see cref="Land"/>): only what a parry needs.
    /// </para>
    /// Main thread.
    /// </summary>
    internal static class SteveParry
    {
        /// <summary>How long after the click the punch counts as Steve's (s): its active frames start a few frames in and last six physics steps.</summary>
        private const float Window = 0.3f;
        /// <summary>The Feedbacker's number in ULTRAKILL's arms (FistControl).</summary>
        private const int Feedbacker = 0;

        private static readonly AccessTools.FieldRef<Punch, float> Damage = AccessTools.FieldRefAccess<Punch, float>("damage");
        private static readonly AccessTools.FieldRef<Punch, AudioSource> Sound = AccessTools.FieldRefAccess<Punch, AudioSource>("aud");
        private static readonly AccessTools.FieldRef<FistControl, int> ArmNumber = AccessTools.FieldRefAccess<FistControl, int>("currentVarNum");
        private static readonly AccessTools.FieldRef<Punch, LayerMask> Walls = AccessTools.FieldRefAccess<Punch, LayerMask>("environmentMask");
        private static readonly AccessTools.FieldRef<Punch, string> Hitter = AccessTools.FieldRefAccess<Punch, string>("hitter");

        private static float until = -1f;
        private static Punch punch;
        private static float savedDamage;
        private static LayerMask savedWalls;
        /// <summary>The arm V1 had before Steve's first parry switched it to the Feedbacker, or -1 (put back when V1 mode is on again).</summary>
        private static int armBefore = -1;

        /// <summary>A punch of Steve's is out: hits that aren't parries do nothing (<see cref="Patches"/>).</summary>
        public static bool Punching => Time.unscaledTime < until;

        /// <summary>
        /// Development ({"t":"debug","what":"steveautoparry","on":1}, demo 54): Steve "clicks" whenever there's something to parry (an enemy
        /// near V1 that can be parried now, an enemy's shot within reach), so a scripted test tells whether a click in time parries.
        /// </summary>
        public static bool AutoParry { get; set; }

        /// <summary>Development: <see cref="AutoParry"/>'s check, every frame while Steve watches.</summary>
        public static void Auto(Infighting infighting, NewMovement v1)
        {
            if (!AutoParry || v1 == null || Punching)
            {
                return;
            }

            Vector3 eye = MonoSingleton<CameraController>.Instance != null ? MonoSingleton<CameraController>.Instance.GetDefaultPos() : v1.transform.position;
            bool now = infighting.AnyParryableNear(eye, 6f);
            if (!now)
            {
                foreach (Collider c in Physics.OverlapSphere(eye, 6f, 16384, QueryTriggerInteraction.Collide))
                {
                    Projectile shot = c.attachedRigidbody != null ? c.attachedRigidbody.GetComponent<Projectile>() : c.GetComponent<Projectile>();
                    if (shot != null && !shot.playerBullet && !shot.unparryable)
                    {
                        now = true;
                        break;
                    }
                }
            }

            if (now)
            {
                Plugin.Log.LogInfo("steve's parry: auto click (something to parry is in reach)");
                OnClick(true);
            }
        }

        /// <summary>Development: the first few clicks that punched or didn't, and why.</summary>
        private static int clicks;
        private static int refused;

        private static void Why(string why)
        {
            if (refused++ < 5)
            {
                Plugin.Log.LogInfo("steve's parry: no punch for Steve's click: " + why);
            }
        }

        /// <summary>{"t":"steveparry"}: Steve's left click.</summary>
        public static void OnClick(bool steve)
        {
            FistControl fists = MonoSingleton<FistControl>.Instance;
            if (!steve || fists == null || Punching)
            {
                Why(!steve ? "Steve isn't watching" : fists == null ? "no arms" : "a punch is still out");
                return;
            }

            if (fists.currentPunch == null || fists.currentPunch.type != FistType.Standard)
            {
                // only the Feedbacker parries (as in ULTRAKILL)
                int before = ArmNumber(fists);
                if (!fists.ForceArm(Feedbacker))
                {
                    Why("V1 has no Feedbacker");
                    return;
                }

                if (armBefore < 0)
                {
                    armBefore = before;
                }
            }

            Punch p = fists.currentPunch;
            if (p == null || !p.ready)
            {
                Why(p == null ? "no punch" : "the Feedbacker isn't ready (" + (p.gameObject.activeInHierarchy ? "its arm is out" : "its arm is switched off") + ")");
                return;
            }

            if (clicks++ < 3)
            {
                Plugin.Log.LogInfo("steve's parry: a Feedbacker punch for Steve's click");
            }

            punch = p;
            savedDamage = Damage(p);
            Damage(p) = 0f;
            savedWalls = Walls(p);
            Walls(p) = 0;
            until = Time.unscaledTime + Window;
            p.PunchStart();
            AudioSource whoosh = Sound(p);
            if (whoosh != null)
            {
                whoosh.Stop();
            }
        }

        /// <summary>Every frame: the punch's own damage back once Steve's is over; V1's own arm back once V1 mode is on.</summary>
        public static void Update(bool steve)
        {
            if (punch != null && !Punching)
            {
                Damage(punch) = savedDamage;
                Walls(punch) = savedWalls;
                punch = null;
            }

            FistControl fists = steve || armBefore < 0 ? null : MonoSingleton<FistControl>.Instance;
            if (fists != null)
            {
                fists.ForceArm(armBefore);
                armBefore = -1;
            }
        }

        /// <summary>
        /// The patch on PunchSuccess, in its place while the punch is Steve's: it lands only on one of ULTRAKILL's own enemies, with no
        /// damage and no push (the first try let it land only on one that could be parried that moment: a Filth's lunge is parryable for a
        /// few frames, and ULTRAKILL also counts a punch that landed just before, so none were parried). Minecraft's mobs and other players'
        /// enemies: Steve's swing in Minecraft hits those. As PunchSuccess delivers it (the punch's hitter, so the enemy's own parry check
        /// runs), without its heavy hit sound, hitstop, shake and jab (round 38); and not through a wall, which the punch no longer checks.
        /// </summary>
        public static void Land(Punch p, Vector3 point, Transform target)
        {
            if (target == null)
            {
                return;
            }

            if (target.TryGetComponent(out ParryHelper helper) && helper.target != null)
            {
                target = helper.target;
            }

            // the parts PunchSuccess hurts: an enemy's tagged parts, and an Idol or Deathcatcher itself
            EnemyIdentifier eid = null;
            if (target.CompareTag("Enemy") || target.CompareTag("Armor") || target.CompareTag("Head") || target.CompareTag("Body") || target.CompareTag("Limb") || target.CompareTag("EndLimb"))
            {
                eid = target.TryGetComponent(out EnemyIdentifierIdentifier part) ? part.eid : null;
            }
            else if (target.TryGetComponent(out EnemyIdentifier whole) && (whole.enemyType == EnemyType.Idol || whole.enemyType == EnemyType.Deathcatcher))
            {
                eid = whole;
            }

            bool lands = eid != null && eid.GetComponent<StandIn>() == null;
            CameraController cc = MonoSingleton<CameraController>.Instance;
            bool wall = lands && cc != null && Physics.Linecast(cc.GetDefaultPos(), point, LayerMaskDefaults.Get(LMD.Environment), QueryTriggerInteraction.Ignore);
            if (landings++ < 5)
            {
                Plugin.Log.LogInfo("steve's parry: the punch reached " + target.name + (!lands ? " (not one of ULTRAKILL's own enemies: nothing)" : " (" + eid.enemyType + (wall ? ", behind a wall: nothing)" : ")")));
            }

            if (!lands || wall)
            {
                return;
            }

            eid.hitter = Hitter(p);
            eid.DeliverDamage(target.gameObject, Vector3.zero, point, 0f, false);
        }

        private static int landings;

        /// <summary>A parry is under way (the patch on NewMovement.Parry, round 37): its impact frame is the only one of Steve's that freezes Minecraft.</summary>
        public static bool Parrying { get; set; }

        /// <summary>Development: the first few of Steve's punches' first active frames, and whether they parried.</summary>
        private static int frames;

        public static void FirstFrame(Punch p)
        {
            if (frames++ < 3)
            {
                // development: where the punch looks from and to, and the nearest enemy part (the punch reaches 4 units ahead)
                CameraController cc = MonoSingleton<CameraController>.Instance;
                Vector3 from = cc.GetDefaultPos();
                Vector3 look = cc.transform.forward;
                int mask = LayerMaskDefaults.Get(LMD.Enemies);
                string ahead = Physics.SphereCast(from, 1f, look, out RaycastHit hit, 4f, mask, QueryTriggerInteraction.Collide) ? hit.collider.name + " " + hit.distance.ToString("0.0") : "nothing";
                string near = "none";
                float nearest = float.MaxValue;
                foreach (Collider c in Physics.OverlapSphere(from, 8f, mask, QueryTriggerInteraction.Collide))
                {
                    float d = Vector3.Distance(from, c.bounds.ClosestPoint(from));
                    if (d < nearest)
                    {
                        nearest = d;
                        near = c.name + " " + d.ToString("0.0") + " off, " + Vector3.Angle(look, c.bounds.center - from).ToString("0") + " degrees from the look";
                    }
                }

                // round 38: a floor or wall in the punch's reach is where its thud would have played
                string wall = Physics.Raycast(from, look, out RaycastHit block, 4f, savedWalls, QueryTriggerInteraction.Ignore) ? (block.distance / Coords.Scale).ToString("0.0") + " blocks ahead" : "none in reach";
                Plugin.Log.LogInfo("steve's parry: the punch is out" + (p.parriedSomething ? ", parried" : p.hitSomething ? ", hit something" : ", nothing to parry yet")
                    + "; from " + from + " looking " + look + ", ahead: " + ahead + "; the nearest enemy part: " + near + "; a floor or wall: " + wall);
            }
        }

        /// <summary>A parry came of it (a patch on NewMovement.Parry): Minecraft heals Steve.</summary>
        public static void Parried(Link link)
        {
            Plugin.Log.LogInfo("steve's parry: parried");
            link?.Send(new Newtonsoft.Json.Linq.JObject { ["t"] = "steveparried" });
        }
    }
}
