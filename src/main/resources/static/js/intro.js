(function () {
  var panel = document.getElementById("search"), pull = document.getElementById("pull");
  if (!panel || !pull) return;
  var start = null, lock = 0;
  var label = document.createTextNode(""); pull.textContent = ""; pull.appendChild(document.createElement("i")); pull.appendChild(label);
  function closed() { return document.body.classList.contains("intro"); }
  function atTop() { return window.scrollY <= 0; }
  function blocked(t) { return document.querySelector(".bp-back, .modal-back") || (t && t.closest && t.closest("#bl")); }
  var hero = document.querySelector(".hero");
  var still = window.matchMedia("(prefers-reduced-motion:reduce)").matches;
  function apply(shut) {
    document.body.classList.toggle("intro", shut);
    label.textContent = shut ? "Swipe up or click to continue" : "Swipe down or click to close";
  }
  function tops() { return { panel: panel.getBoundingClientRect().top, hero: (hero.querySelector("h1") || hero).getBoundingClientRect().top }; }
  function slide(el, from, to, hold) {
    return el.animate([{ transform: "translateY(" + from + "px)" }, { transform: "translateY(" + to + "px)" }],
        { duration: still ? 0 : 650, easing: "cubic-bezier(.22,.8,.26,1)", fill: hold ? "forwards" : "none" });
  }
  function set(shut) {
    if (Date.now() < lock || shut === closed()) return;
    lock = Date.now() + 700;
    if (shut) window.scrollTo(0, 0);
    var before = tops();
    apply(shut);
    var after = tops();
    var done = function () { window.dispatchEvent(new Event("resize")); };
    if (!shut) {
      slide(panel, before.panel - after.panel, 0);
      slide(hero, before.hero - after.hero, 0).onfinish = done;
      return;
    }
    apply(false);
    var a = slide(panel, 0, after.panel - before.panel, true), b = slide(hero, 0, after.hero - before.hero, true);
    b.onfinish = function () { apply(true); a.cancel(); b.cancel(); done(); };
  }
  apply(true);
  pull.addEventListener("click", function (e) { e.stopPropagation(); set(!closed()); });
  panel.addEventListener("click", function () { if (closed()) set(false); });
  window.addEventListener("wheel", function (e) {
    if (blocked(e.target)) return;
    if (e.deltaY > 10) set(false); else if (e.deltaY < -10 && atTop()) set(true);
  }, { passive: true });
  function begin(x, y, t) { start = blocked(t) ? null : { x: x, y: y, top: atTop() }; }
  function move(x, y) {
    if (!start) return;
    var dx = x - start.x, dy = y - start.y;
    if (Math.abs(dy) < 50 || Math.abs(dy) < Math.abs(dx)) return;
    if (dy < 0) set(false); else if (start.top) set(true);
    start = null;
  }
  window.addEventListener("touchstart", function (e) { begin(e.touches[0].clientX, e.touches[0].clientY, e.target); }, { passive: true });
  window.addEventListener("touchmove", function (e) { move(e.touches[0].clientX, e.touches[0].clientY); }, { passive: true });
  panel.addEventListener("mousedown", function (e) { begin(e.clientX, e.clientY, e.target); });
  window.addEventListener("mouseup", function (e) { move(e.clientX, e.clientY); start = null; });
})();