using System.Collections.Generic;
using Newtonsoft.Json.Linq;
using UnityEngine;

namespace UKPassthrough
{
    /// <summary>
    /// ULTRAKILL's picture while Steve has the controls (round 36, the user's request: "if one player switches to steve, the player who is
    /// steve should still be able to see all the ultrakill stuff and see the other player as v1"). With V1 mode off, Minecraft sends its own
    /// camera every frame ({"t":"eye","n":number,"p":[x,y,z],"r":[yaw,pitch],"fov":vertical degrees}); while ULTRAKILL draws, its main
    /// camera goes there with that field of view (as <see cref="ThirdPerson"/> moves it), leaving out V1's arms and guns and everything
    /// the HUD camera draws, and <see cref="Layering"/> leaves out the HUD. The picture goes to Minecraft as while V1 drives, with the
    /// camera's number (<see cref="SharedFrame"/>'s flag 8), and has what ULTRAKILL has around Steve: the other players' V1s, their
    /// enemies and shots, this ULTRAKILL's own enemies, blood. V1 itself waits at Steve's feet meanwhile, unseen and unhurt
    /// (<see cref="Arena"/>), since round 37 looking where he looks, as the one ULTRAKILL's enemies go for and hurt (his damage in
    /// Minecraft) and the one whose Feedbacker parries for his left click (<see cref="SteveParry"/>). Main thread.
    /// </summary>
    internal sealed class SteveView
    {
        /// <summary>A camera from Minecraft older than this (s): it stopped sending (V1 mode back on, a screen open), and no picture is drawn.</summary>
        private const float FreshFor = 0.5f;

        private readonly List<Renderer> renderers = new List<Renderer>();
        private readonly List<Renderer> hidden = new List<Renderer>();
        private readonly List<CanvasRenderer> canvasRenderers = new List<CanvasRenderer>();
        private readonly List<CanvasRenderer> culled = new List<CanvasRenderer>();
        private double x, y, z;
        private float yaw, pitch, roll;
        private float eyeAt = -10f;
        private Camera moved;
        private Camera hud;
        private Vector3 savedLocalPosition;
        private Quaternion savedLocalRotation;
        private float savedFov;
        private int savedHudMask;
        private int viewModelLayer = -1;

        public SteveView()
        {
            Camera.onPostRender += this.AfterRender;
        }

        /// <summary>Minecraft's camera came lately.</summary>
        public bool Fresh => Time.unscaledTime - this.eyeAt < FreshFor;

        /// <summary>This frame is drawn from Minecraft's camera (from just before rendering until the next frame).</summary>
        public bool Active { get; private set; }

        /// <summary>The camera this frame is drawn from (Unity), its field of view, and the number Minecraft gave it.</summary>
        public Vector3 CameraPosition { get; private set; }

        public Quaternion CameraRotation { get; private set; }

        public float Fov { get; private set; } = 70f;

        public int Number { get; private set; }

        /// <summary>Where Steve looks (Minecraft's yaw and pitch, without the view's bob), for V1 waiting at his feet (round 37: its parries).</summary>
        public float LookYaw { get; private set; }

        public float LookPitch { get; private set; }

        /// <summary>Steve's feet this frame ("pl", round 37), where V1 waits for him, or null.</summary>
        public Vector3? Feet { get; private set; }

        /// <summary>
        /// {"t":"eye","n":number,"p":[x,y,z],"r":[yaw,pitch,roll],"fov":vertical degrees,"pl":[Steve's feet],"look":[yaw,pitch]}: Minecraft's
        /// camera this frame (since round 37 with its view bob and hurt tilt in it, hence the roll), and where Steve is and looks.
        /// </summary>
        public void OnEye(JObject m)
        {
            if (!(m["p"] is JArray p) || p.Count != 3 || !(m["r"] is JArray r) || r.Count < 2)
            {
                return;
            }

            if (!this.Fresh)
            {
                Plugin.Log.LogInfo("steve's view: Minecraft's camera comes (V1 mode off): ULTRAKILL's picture is drawn from it");
            }

            this.x = (double)p[0];
            this.y = (double)p[1];
            this.z = (double)p[2];
            this.yaw = (float)r[0];
            this.pitch = (float)r[1];
            this.roll = r.Count > 2 ? (float)r[2] : 0f;
            this.Fov = Mathf.Clamp((float?)m["fov"] ?? 70f, 1f, 179f);
            this.Number = (int?)m["n"] ?? 0;
            this.eyeAt = Time.unscaledTime;
            this.Feet = m["pl"] is JArray f && f.Count == 3 && Coords.HasOrigin ? Coords.ToUnity((double)f[0], (double)f[1], (double)f[2]) : (Vector3?)null;
            this.LookYaw = m["look"] is JArray l && l.Count == 2 ? (float)l[0] : this.yaw;
            this.LookPitch = m["look"] is JArray l2 && l2.Count == 2 ? (float)l2[1] : this.pitch;
        }

        /// <summary>
        /// Right before rendering (Arena, after <see cref="ThirdPerson"/>): with <paramref name="on"/>, the main camera goes to Minecraft's
        /// until it and the HUD camera have drawn.
        /// </summary>
        public void BeforeRender(bool on)
        {
            this.Restore();
            this.Active = false;
            CameraController cc = on && Coords.HasOrigin ? MonoSingleton<CameraController>.Instance : null;
            NewMovement player = cc != null ? MonoSingleton<NewMovement>.Instance : null;
            if (cc == null || cc.cam == null || player == null)
            {
                return;
            }

            if (this.viewModelLayer < 0)
            {
                this.viewModelLayer = LayerMask.NameToLayer("AlwaysOnTop");
            }

            Camera cam = cc.cam;
            Transform t = cam.transform;
            this.savedLocalPosition = t.localPosition;
            this.savedLocalRotation = t.localRotation;
            this.savedFov = cam.fieldOfView;
            // Minecraft's yaw and pitch are Unity's y and x euler angles under Coords' mapping, and its roll carries over (as V1's camera's, Arena.SendCamera)
            this.CameraPosition = Coords.ToUnity(this.x, this.y, this.z);
            this.CameraRotation = Quaternion.Euler(this.pitch, this.yaw, this.roll);
            t.SetPositionAndRotation(this.CameraPosition, this.CameraRotation);
            cam.fieldOfView = this.Fov;
            this.moved = cam;
            // V1's arms, guns and the style meter: the HUD camera (a child of the main camera, drawn after it) draws nothing this frame
            Transform hudCamera = t.Find("HUD Camera");
            this.hud = hudCamera != null ? hudCamera.GetComponent<Camera>() : null;
            if (this.hud != null)
            {
                this.savedHudMask = this.hud.cullingMask;
                this.hud.cullingMask = 0;
            }

            this.HideViewModels(player.transform);
            this.Active = true;
        }

        /// <summary>The first-person arms and guns (the AlwaysOnTop layer under V1), and their little screens, are left out until the frame has been drawn.</summary>
        private void HideViewModels(Transform root)
        {
            root.GetComponentsInChildren(false, this.renderers);
            foreach (Renderer r in this.renderers)
            {
                if (r.gameObject.layer == this.viewModelLayer && !r.forceRenderingOff)
                {
                    r.forceRenderingOff = true;
                    this.hidden.Add(r);
                }
            }

            root.GetComponentsInChildren(false, this.canvasRenderers);
            foreach (CanvasRenderer r in this.canvasRenderers)
            {
                if (r.gameObject.layer == this.viewModelLayer && !r.cull)
                {
                    r.cull = true;
                    this.culled.Add(r);
                }
            }
        }

        /// <summary>After the HUD camera (or the main camera, if there's none) has drawn: back to V1's eyes.</summary>
        private void AfterRender(Camera cam)
        {
            if (this.moved != null && cam != null && (this.hud != null ? cam == this.hud : cam == this.moved))
            {
                this.Restore();
            }
        }

        private void Restore()
        {
            if (this.moved != null)
            {
                Transform t = this.moved.transform;
                t.localPosition = this.savedLocalPosition;
                t.localRotation = this.savedLocalRotation;
                this.moved.fieldOfView = this.savedFov;
                this.moved = null;
            }

            if (this.hud != null)
            {
                this.hud.cullingMask = this.savedHudMask;
                this.hud = null;
            }

            foreach (Renderer r in this.hidden)
            {
                if (r != null)
                {
                    r.forceRenderingOff = false;
                }
            }

            foreach (CanvasRenderer r in this.culled)
            {
                if (r != null)
                {
                    r.cull = false;
                }
            }

            this.hidden.Clear();
            this.culled.Clear();
        }
    }
}
