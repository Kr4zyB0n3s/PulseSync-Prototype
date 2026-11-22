// Layout switcher: picks mobile/desktop layout automatically and lets the user override it with the icon button.
(function () {
  var d = document.documentElement, KEY = "ps-view", choice = null;
  try { choice = localStorage.getItem(KEY); } catch (e) {}

  function apply() {
    var mobile = choice ? choice === "mobile" : window.matchMedia("(max-width:900px)").matches;
    d.classList.toggle("mobile", mobile);
    // mobile view chosen on a wide screen -> show a centred phone-width column
    d.classList.toggle("framed", mobile && choice === "mobile" && window.innerWidth > 900);
    var mv = document.querySelector("meta[name=viewport]");
    if (mv) mv.content = (choice === "desktop" && screen.width < 900) ? "width=1100" : "width=device-width, initial-scale=1";
  }
  apply();
  window.addEventListener("resize", apply);

  var PHONE = '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="7" y="2" width="10" height="20" rx="2.5"/><path d="M11 18h2"/></svg>';
  var MONITOR = '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="2" y="3" width="20" height="13" rx="2"/><path d="M8 21h8M12 16v5"/></svg>';

  document.addEventListener("DOMContentLoaded", function () {
    var btn = document.createElement("button");
    btn.type = "button"; btn.className = "vt";
    function paint() {
      var m = d.classList.contains("mobile"), label = m ? "Switch to desktop view" : "Switch to mobile view";
      btn.innerHTML = m ? MONITOR : PHONE; btn.title = label; btn.setAttribute("aria-label", label);
    }
    document.addEventListener("click", function (e) {
      if (!e.target.closest(".vt")) return;
      choice = d.classList.contains("mobile") ? "desktop" : "mobile";
      try { localStorage.setItem(KEY, choice); } catch (err) {}
      apply(); paint();
    });
    var host = document.querySelector(".bar") || document.querySelector(".topbar");
    if (host) { var f = host.querySelector("form"); host.insertBefore(btn, f); } else { btn.classList.add("float"); document.body.appendChild(btn); }
    paint(); window.addEventListener("resize", paint);
  });
})();
