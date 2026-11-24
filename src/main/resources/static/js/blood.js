/* PulseSync blood transition.
   PSBlood.go("up", null, fn)      blood pools rise like bubbles from the bottom edge and cover the screen
   PSBlood.go("burst", {x,y}, fn)  blood wells out of a point (the Login button) and covers the screen
   fn() runs once the screen is fully red; the next page then loads red and the blood flows away upward. */
(function () {
  var KEY = "ps-blood", cv, ctx, W, H, raf, busy = false;
  var reduce = window.matchMedia && matchMedia("(prefers-reduced-motion: reduce)").matches;
  var ease = function (t) { return t < .5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2; };
  var clamp = function (v) { return v < 0 ? 0 : v > 1 ? 1 : v; };
  var rnd = function (a, b) { return a + Math.random() * (b - a); };

  function make() {
    cv = document.createElement("canvas"); cv.setAttribute("aria-hidden", "true");
    cv.style.cssText = "position:fixed;left:0;top:0;width:100%;height:100%;z-index:2147483000";
    document.documentElement.appendChild(cv);
    var d = Math.min(window.devicePixelRatio || 1, 2);
    W = window.innerWidth; H = window.innerHeight;
    cv.width = W * d; cv.height = H * d; ctx = cv.getContext("2d"); ctx.setTransform(d, 0, 0, d, 0, 0);
  }
  function drop() { cancelAnimationFrame(raf); if (cv && cv.parentNode) cv.parentNode.removeChild(cv); cv = null; busy = false; }

  function liquid() { var g = ctx.createLinearGradient(0, 0, 0, H); g.addColorStop(0, "#c7161f"); g.addColorStop(1, "#7d0a11"); return g; }
  function bubble(x, y, r) {
    if (r < 1) return;
    var g = ctx.createRadialGradient(x - r * .35, y - r * .4, r * .05, x, y, r);
    g.addColorStop(0, "#e8333a"); g.addColorStop(.55, "#b5131b"); g.addColorStop(1, "#8a0c13");
    ctx.beginPath(); ctx.arc(x, y, r, 0, 6.2832); ctx.fillStyle = g; ctx.fill();
    ctx.lineWidth = Math.max(1, r * .06); ctx.strokeStyle = "rgba(255,150,150,.35)"; ctx.stroke();
    ctx.beginPath(); ctx.arc(x - r * .38, y - r * .42, r * .2, 0, 6.2832); ctx.fillStyle = "rgba(255,255,255,.38)"; ctx.fill();
  }
  function wave(x, t, amp) { return Math.sin(x * .011 + t * 9) * amp + Math.sin(x * .027 - t * 7) * amp * .5; }
  function solid() { ctx.fillStyle = liquid(); ctx.fillRect(0, 0, W, H); }

  /* ---- cover: bubbles rise, a wavy pool fills the screen ---- */
  function up(done) {
    var D = 1600, n = Math.round(Math.min(120, Math.max(45, W / 12))), b = [], t0 = performance.now(), R = Math.max(W, H);
    for (var i = 0; i < n; i++) b.push({ x: rnd(0, W), r: rnd(R * .02, R * .075), d: rnd(0, .42), s: rnd(.8, 1.15), p: rnd(0, 6.3) });
    (function frame(now) {
      var t = clamp((now - t0) / D), L = ease(clamp((t - .12) / .88));
      ctx.clearRect(0, 0, W, H);
      var base = H * (1 - L * 1.12), amp = 22 * (1 - L) + 2;
      ctx.beginPath(); ctx.moveTo(0, H + 4);
      for (var x = 0; x <= W + 8; x += 8) ctx.lineTo(x, base + wave(x, t, amp));
      ctx.lineTo(W, H + 4); ctx.closePath(); ctx.fillStyle = liquid(); ctx.fill();
      b.forEach(function (o) {
        var u = ease(clamp((t - o.d) / .6)); if (u <= 0 || u >= 1) return;
        var y = H + o.r - u * (H + o.r * 2) * o.s, r = o.r * (.55 + .7 * Math.sin(u * 3.14));
        bubble(o.x + Math.sin(u * 8 + o.p) * 14, y, r);
      });
      if (t < 1) raf = requestAnimationFrame(frame); else { solid(); done(); }
    })(t0);
  }

  /* ---- cover: blood wells out of a point ---- */
  function burst(o, done) {
    var D = 1400, t0 = performance.now(), ox = o.x, oy = o.y, n = 70, b = [];
    var far = Math.max(Math.hypot(ox, oy), Math.hypot(W - ox, oy), Math.hypot(ox, H - oy), Math.hypot(W - ox, H - oy)) * 1.12;
    for (var i = 0; i < n; i++) b.push({ a: rnd(0, 6.2832), k: rnd(1.0, 1.4), r: rnd(far * .015, far * .06), d: rnd(0, .25) });
    (function frame(now) {
      var t = clamp((now - t0) / D), e = ease(t), Rr = far * e, wob = (1 - t) * .09 + .01;
      ctx.clearRect(0, 0, W, H);
      b.forEach(function (p) {
        var u = ease(clamp((t - p.d) / .75)), dist = Rr * p.k * (.9 + .1 * u);
        if (u <= 0 || dist > far * 1.25) return;
        bubble(ox + Math.cos(p.a) * dist, oy + Math.sin(p.a) * dist, p.r * (.5 + u * .6));
      });
      ctx.beginPath();
      for (var s = 0; s <= 120; s++) {
        var th = s / 120 * 6.2832, r = Rr * (1 + wob * Math.sin(th * 5 + t * 12) + wob * .6 * Math.sin(th * 9 - t * 15));
        var x = ox + Math.cos(th) * r, y = oy + Math.sin(th) * r; s ? ctx.lineTo(x, y) : ctx.moveTo(x, y);
      }
      ctx.closePath(); ctx.fillStyle = liquid(); ctx.fill();
      if (t < 1) raf = requestAnimationFrame(frame); else { solid(); done(); }
    })(t0);
  }

  /* ---- next page: the red flows away upward, leaving a few drips ---- */
  function reveal() {
    var D = 1200, t0 = performance.now(), d = [];
    for (var i = 0; i < 26; i++) d.push({ x: rnd(0, W), r: rnd(6, 26), lag: rnd(10, 150) });
    cv.style.pointerEvents = "none";
    (function frame(now) {
      var t = clamp((now - t0) / D), L = ease(t), edge = H * (1 - L * 1.1), amp = 20 * (1 - L) + 2;
      ctx.clearRect(0, 0, W, H);
      ctx.beginPath(); ctx.moveTo(0, -4);
      for (var x = 0; x <= W + 8; x += 8) ctx.lineTo(x, edge + wave(x, t, amp));
      ctx.lineTo(W, -4); ctx.closePath(); ctx.fillStyle = liquid(); ctx.fill();
      d.forEach(function (p) { bubble(p.x, edge + wave(p.x, t, amp) + p.lag * (1 - L), p.r * (1 - L)); });
      if (t < 1) raf = requestAnimationFrame(frame); else drop();
    })(t0);
  }

  function go(mode, origin, fn) {
    if (busy) return; busy = true;
    if (reduce) { try { sessionStorage.setItem(KEY, "1"); } catch (e) {} fn(); return; }
    make();
    var finish = function () { try { sessionStorage.setItem(KEY, "1"); } catch (e) {} fn(); setTimeout(drop, 9000); };
    if (mode === "burst") burst(origin || { x: W / 2, y: H / 2 }, finish); else up(finish);
  }
  window.PSBlood = { go: go };

  /* arriving after a transition: start fully red, then flow away */
  var flag = false;
  try { flag = sessionStorage.getItem(KEY) === "1"; sessionStorage.removeItem(KEY); } catch (e) {}
  if (flag && !reduce) {
    make(); solid(); busy = true;
    var start = function () { requestAnimationFrame(function () { setTimeout(reveal, 120); }); };
    if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", start); else start();
  }
  window.addEventListener("pageshow", function (e) { if (e.persisted) drop(); });
})();
