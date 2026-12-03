(function () {
  var reduce = window.matchMedia && matchMedia("(prefers-reduced-motion:reduce)").matches;

  var sl = document.getElementById("slider");
  if (sl) {
    var track = sl.querySelector(".sl-track"), slides = [].slice.call(track.children), dotsBox = sl.querySelector(".sl-dots");
    var i = 0, timer = null, startX = null, dx = 0;
    var dots = slides.map(function (_, n) {
      var b = document.createElement("button"); b.type = "button"; b.setAttribute("aria-label", "Show slide " + (n + 1));
      b.addEventListener("click", function () { go(n); restart(); }); dotsBox.appendChild(b); return b;
    });
    function go(n) {
      i = (n + slides.length) % slides.length;
      var s = slides[i], off = sl.clientWidth / 2 - (s.offsetLeft + s.offsetWidth / 2);
      track.style.transform = "translateX(" + off + "px)";
      slides.forEach(function (el, k) { el.classList.toggle("on", k === i); });
      dots.forEach(function (d, k) { d.classList.toggle("on", k === i); });
    }
    function restart() { clearInterval(timer); if (!reduce) timer = setInterval(function () { go(i + 1); }, 3500); }
    sl.addEventListener("mouseenter", function () { clearInterval(timer); });
    sl.addEventListener("mouseleave", restart);
    sl.addEventListener("focus", function () { clearInterval(timer); });
    sl.addEventListener("blur", restart);
    sl.addEventListener("pointerdown", function (e) { startX = e.clientX; dx = 0; sl.classList.add("drag"); });
    window.addEventListener("pointermove", function (e) { if (startX !== null) dx = e.clientX - startX; });
    window.addEventListener("pointerup", function () {
      if (startX === null) return; sl.classList.remove("drag");
      if (Math.abs(dx) > 40) { go(i + (dx < 0 ? 1 : -1)); restart(); } startX = null;
    });
    // Trackpad / mouse-wheel swipe: a horizontal two-finger swipe moves one slide per gesture.
    var wheelLock = false;
    sl.addEventListener("wheel", function (e) {
      var horiz = Math.abs(e.deltaX) > Math.abs(e.deltaY) || (e.shiftKey && e.deltaY);
      if (!horiz) return;                                   // plain vertical scroll still scrolls the page
      e.preventDefault();
      var d = Math.abs(e.deltaX) > Math.abs(e.deltaY) ? e.deltaX : e.deltaY;
      if (wheelLock || Math.abs(d) < 8) return;
      wheelLock = true; go(i + (d > 0 ? 1 : -1)); restart();
      setTimeout(function () { wheelLock = false; }, 650);  // swallow the momentum tail of the same swipe
    }, { passive: false });
    // Keyboard: Left / Right arrow keys (ignored while typing or when a dialog is open).
    sl.tabIndex = 0;
    document.addEventListener("keydown", function (e) {
      if (e.key !== "ArrowLeft" && e.key !== "ArrowRight") return;
      if (e.altKey || e.ctrlKey || e.metaKey || e.shiftKey || e.defaultPrevented) return;
      var t = e.target, tag = t && t.tagName;
      if (tag === "INPUT" || tag === "TEXTAREA" || tag === "SELECT" || (t && t.isContentEditable)) return;
      if (document.querySelector(".bp-back, .modal-back")) return;
      e.preventDefault(); go(i + (e.key === "ArrowRight" ? 1 : -1)); restart();
    });
    window.addEventListener("resize", function () { go(i); });
    window.addEventListener("load", function () { go(i); });
    go(0); restart();
  }

  var dr = document.getElementById("drives");
  if (dr) {
    var cards = [].slice.call(dr.children);
    if ("IntersectionObserver" in window && !reduce) {
      var io = new IntersectionObserver(function (es) {
        es.forEach(function (e) { if (e.isIntersecting) { var k = cards.indexOf(e.target); setTimeout(function () { e.target.classList.add("in"); }, k * 120); io.unobserve(e.target); } });
      }, { threshold: .2 });
      cards.forEach(function (c) { io.observe(c); });
    } else cards.forEach(function (c) { c.classList.add("in"); });
    document.querySelectorAll(".dr-arrow").forEach(function (b) {
      b.addEventListener("click", function () { dr.scrollBy({ left: (+b.dataset.dir) * (cards[0].offsetWidth + 16), behavior: "smooth" }); });
    });
  }
})();
