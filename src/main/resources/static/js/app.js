// ---------- button ripple ----------
document.addEventListener("click", e => {
  const b = e.target.closest(".btn"); if (!b) return;
  const r = document.createElement("span"), d = Math.max(b.clientWidth, b.clientHeight), k = b.getBoundingClientRect();
  r.className = "ripple";
  r.style.cssText = `width:${d}px;height:${d}px;left:${e.clientX - k.left - d / 2}px;top:${e.clientY - k.top - d / 2}px`;
  b.appendChild(r); setTimeout(() => r.remove(), 600);
});

// ---------- live date + time (dashboard) ----------
const clock = document.getElementById("clock");
if (clock) {
  const tick = () => clock.textContent = new Date().toLocaleString([], {month: "short", day: "numeric", year: "numeric", hour: "2-digit", minute: "2-digit"});
  tick(); setInterval(tick, 1000);
}

// ---------- toast dismiss ----------
document.querySelectorAll(".toast .x").forEach(x => x.addEventListener("click", () => x.closest(".toast").remove()));

// ---------- styled confirm box (replaces window.confirm) ----------
function askConfirm(text) {
  return new Promise(resolve => {
    const back = document.createElement("div"); back.className = "modal-back";
    back.innerHTML = '<div class="modal" role="alertdialog" aria-modal="true"><span class="ico bad">!</span><p></p>' +
      '<div class="acts"><button type="button" class="btn ghost sm" data-r="0">Cancel</button><button type="button" class="btn sm" data-r="1">Confirm</button></div></div>';
    back.querySelector("p").textContent = text;
    const done = v => { document.removeEventListener("keydown", onKey); back.remove(); resolve(v); };
    const onKey = e => { if (e.key === "Escape") done(false); };
    back.addEventListener("click", e => { if (e.target === back) done(false); const b = e.target.closest("[data-r]"); if (b) done(b.dataset.r === "1"); });
    document.addEventListener("keydown", onKey);
    document.body.appendChild(back); back.querySelector('[data-r="0"]').focus();
  });
}
document.addEventListener("submit", e => {
  const f = e.target, q = f.dataset && f.dataset.confirm;
  if (!q || f.dataset.ok) return;
  e.preventDefault();
  askConfirm(q).then(ok => { if (ok) { f.dataset.ok = "1"; f.submit(); } });
});

// ---------- record page: expanders + live eligibility ----------
document.querySelectorAll(".xp-head").forEach(b => b.addEventListener("click", () => {
  const ta = b.nextElementSibling, open = b.getAttribute("aria-expanded") === "true";
  b.setAttribute("aria-expanded", String(!open)); ta.classList.toggle("hidden", open); if (!open) ta.focus();
}));

const rec = document.getElementById("rec");
if (rec) {
  const $ = id => document.getElementById(id), num = id => parseFloat($(id).value);
  // keep these in sync with BloodService.deferralReasons (server re-checks on save)
  function reasons() {
    const r = [], age = num("age"), sex = $("sex").value, sys = num("sys"), dia = num("dia"), pul = num("pul"),
          tp = num("tp"), wt = num("wt"), hb = num("hb");
    if (age < 16 || age > 65) r.push("Age must be between 16 and 65.");
    if (wt < 50) r.push("Weight is below 50 kg.");
    if (tp > 37.5) r.push("Temperature is above 37.5 \u00B0C.");
    if (sys < 90 || sys > 180 || dia < 50 || dia > 100) r.push("Blood pressure is outside 90\u2013180 / 50\u2013100.");
    if (pul < 50 || pul > 100) r.push("Pulse rate is outside 50\u2013100 bpm.");
    if (hb < (sex === "Female" ? 125 : 130)) r.push("Hemoglobin is below " + (sex === "Female" ? 125 : 130) + " g/L.");
    if (!$("vid").checked) r.push("A valid ID is required.");
    if (!$("con").checked) r.push("A signed consent form is required.");
    return r;
  }
  const need = ["age", "sex", "sys", "dia", "pul", "tp", "wt", "hb"];
  function evaluate() {
    const v = $("verdict"), t = $("vtext"), ico = v.querySelector(".ico");
    v.className = "verdict"; t.textContent = ""; ico.textContent = "";
    if (need.some(id => $(id).value === "")) { t.textContent = "Fill in the donor details to see if they are eligible."; return; }
    const r = reasons();
    if (!r.length) { v.classList.add("ok"); ico.textContent = "\u2713"; t.textContent = "Donor is eligible to donate."; return; }
    v.classList.add("no"); ico.textContent = "!";
    t.textContent = "Donor is not eligible at this time.";
    const ul = document.createElement("ul"); r.forEach(x => { const li = document.createElement("li"); li.textContent = x; ul.appendChild(li); }); t.appendChild(ul);
  }
  rec.addEventListener("input", evaluate); rec.addEventListener("change", evaluate);
  rec.addEventListener("reset", () => setTimeout(() => { evaluate(); document.querySelectorAll(".xp textarea").forEach(a => a.classList.add("hidden")); document.querySelectorAll(".xp-head").forEach(b => b.setAttribute("aria-expanded", "false")); }));
  // age from date of birth
  $("dob").addEventListener("change", () => {
    const d = new Date($("dob").value); if (isNaN(d)) return;
    const n = new Date(); let a = n.getFullYear() - d.getFullYear();
    if (n < new Date(n.getFullYear(), d.getMonth(), d.getDate())) a--;
    if (a >= 0) { $("age").value = a; evaluate(); }
  });
  evaluate();
}

// ---------- server-rendered message box (permission warnings) ----------
document.addEventListener("click", e => {
  const m = e.target.closest(".modal-back.srv"); if (!m) return;
  if (e.target === m || e.target.closest("[data-close]")) m.remove();
});
document.addEventListener("keydown", e => { if (e.key === "Escape") document.querySelectorAll(".modal-back.srv").forEach(m => m.remove()); });
const warnBtn = document.querySelector(".modal-back.srv [data-close]"); if (warnBtn) warnBtn.focus();

// ---------- login: Admin / Staff / Guest tabs ----------
const lf = document.getElementById("lf");
if (lf) {
  const T = {admin: "Admin Login", staff: "Staff Login", guest: "Guest Access"};
  const sync = () => {
    let on = lf.querySelector("input[name=as]:checked"); if (!on) { on = lf.querySelector("input[name=as]"); on.checked = true; }
    const v = on.value, g = v === "guest";
    document.getElementById("ttl").textContent = T[v];
    document.getElementById("creds").classList.toggle("hidden", g);
    document.getElementById("gnote").classList.toggle("hidden", !g);
    lf.querySelectorAll("#creds input").forEach(i => { i.disabled = g; i.required = !g; });
    document.getElementById("go").textContent = g ? "Continue as Guest" : "Login";
    document.getElementById("clr").classList.toggle("hidden", g);
    document.querySelectorAll("#alt [data-for]").forEach(s => s.classList.toggle("hidden", s.dataset.for !== v));
  };
  lf.addEventListener("change", sync); sync();
}

// ---------- table filter (donors) ----------
document.querySelectorAll("input[data-filter]").forEach(inp => inp.addEventListener("input", () => {
  const q = inp.value.trim().toLowerCase();
  document.querySelectorAll(inp.dataset.filter + " tbody tr").forEach(r => { r.classList.toggle("hidden", q && !r.textContent.toLowerCase().includes(q)); });
}));


// ---------- Clear button: resets the fields of its form to their defaults (keeps the Admin/Staff/Guest tab) ----------
document.addEventListener("click", e => {
  const b = e.target.closest("[data-clear]"); if (!b) return;
  const f = b.closest("form"); if (!f) return;
  f.querySelectorAll("input, select, textarea").forEach(el => {
    if (el.type === "radio" || el.type === "hidden" || el.type === "submit") return;
    if (el.type === "checkbox") el.checked = el.defaultChecked;
    else if (el.tagName === "SELECT") { const i = [...el.options].findIndex(o => o.defaultSelected); el.selectedIndex = i < 0 ? 0 : i; }
    else el.value = el.defaultValue;
    el.dispatchEvent(new Event("input", {bubbles: true}));
  });
  f.querySelectorAll(".notice").forEach(n => n.remove());
  const first = f.querySelector("input:not([type=radio]):not([type=hidden]):not(:disabled), select, textarea"); if (first) first.focus();
});
