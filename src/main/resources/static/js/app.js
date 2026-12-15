document.addEventListener("click", e => {
  const b = e.target.closest(".btn"); if (!b) return;
  const r = document.createElement("span"), d = Math.max(b.clientWidth, b.clientHeight), k = b.getBoundingClientRect();
  r.className = "ripple";
  r.style.cssText = `width:${d}px;height:${d}px;left:${e.clientX - k.left - d / 2}px;top:${e.clientY - k.top - d / 2}px`;
  b.appendChild(r); setTimeout(() => r.remove(), 600);
});

const clock = document.getElementById("clock");
if (clock) {
  const tick = () => clock.textContent = PSDate.stamp();
  tick(); setInterval(tick, 1000);
}

document.querySelectorAll(".toast .x").forEach(x => x.addEventListener("click", () => x.closest(".toast").remove()));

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

document.querySelectorAll(".xp-head").forEach(b => b.addEventListener("click", () => {
  const ta = b.nextElementSibling, open = b.getAttribute("aria-expanded") === "true";
  b.setAttribute("aria-expanded", String(!open)); ta.classList.toggle("hidden", open); if (!open) ta.focus();
}));

const rec = document.getElementById("rec");
if (rec && document.getElementById("rows")) {
  const $ = id => document.getElementById(id), num = id => parseFloat($(id).value);
  const rows = $("rows"), last = () => rows.lastElementChild, lv = (cls) => parseFloat(last().querySelector("." + cls).value);

  function reasons() {
    const r = [], age = num("age"), sex = $("sex").value, sys = lv("sys"), dia = lv("dia"), pul = lv("pul"),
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
  function evaluate() {
    const v = $("verdict"), t = $("vtext"), ico = v.querySelector(".ico");
    v.className = "verdict"; t.textContent = ""; ico.textContent = "";
    const filled = ["age", "sex", "tp", "wt", "hb"].every(id => $(id).value !== "") &&
        ["sys", "dia", "pul"].every(c => last().querySelector("." + c).value !== "");
    if (!filled) { t.textContent = "Fill in the donor details to see if they are eligible."; return; }
    const r = reasons();
    if (!r.length) { v.classList.add("ok"); ico.textContent = "\u2713"; t.textContent = "Donor is eligible to donate."; return; }
    v.classList.add("no"); ico.textContent = "!";
    t.textContent = "Donor is not eligible at this time.";
    const ul = document.createElement("ul"); r.forEach(x => { const li = document.createElement("li"); li.textContent = x; ul.appendChild(li); }); t.appendChild(ul);
  }

  function bmi() {
    const h = num("ht") / 100, w = num("wt");
    $("bmi").value = h > 0 && w > 0 ? (w / (h * h)).toFixed(1) : "";
  }

  $("addAtt").addEventListener("click", () => {
    const prev = last(), row = prev.cloneNode(true);
    prev.querySelectorAll("input,select").forEach(i => i.required = false);
    row.querySelectorAll("input").forEach(i => { if (!i.classList.contains("atn")) i.value = ""; });
    row.querySelector(".atn").value = rows.children.length + 1;
    rows.appendChild(row); renum();
    row.querySelector(".sys").required = row.querySelector(".dia").required = row.querySelector(".pul").required = true;
    row.querySelector(".sys").focus(); evaluate();
  });
  const renum = () => { rows.classList.toggle("multi", rows.children.length > 1); [...rows.children].forEach((r, i) => { r.querySelector(".atn").value = i + 1; }); };
  rows.addEventListener("click", e => {
    const b = e.target.closest(".att-x"); if (!b || rows.children.length < 2) return;
    b.closest(".att-r").remove();
    last().querySelectorAll(".sys,.dia,.pul").forEach(i => i.required = true);
    renum(); evaluate();
  });
  rec.addEventListener("submit", () => {
    [...rows.children].slice(0, -1).forEach(r => r.querySelectorAll("input,select").forEach(i => i.disabled = true));
    ["dd", "mm", "yy"].forEach(id => $(id).disabled = true); $("bmi").disabled = true;
  });
  rec.addEventListener("input", () => { bmi(); evaluate(); }); rec.addEventListener("change", evaluate);
  rec.addEventListener("reset", () => setTimeout(() => {
    while (rows.children.length > 1) rows.removeChild(rows.lastElementChild);
    rows.classList.remove("multi");
    rows.firstElementChild.querySelectorAll(".sys,.dia,.pul").forEach(i => i.required = true);
    bmi(); evaluate();
    document.querySelectorAll(".xp textarea").forEach(a => a.classList.add("hidden"));
    document.querySelectorAll(".xp-head").forEach(b => b.setAttribute("aria-expanded", "false"));
  }));

  const dob = () => {
    const d = +$("dd").value, m = PSDate.month($("mm").value), y = +$("yy").value, bd = $("bd");
    if (bd) bd.value = "";
    if (!d || !m || $("yy").value.length !== 4) return;
    const b = new Date(y, m - 1, d); if (b.getMonth() !== m - 1 || b > new Date()) return;
    if (bd) bd.value = y + "-" + String(m).padStart(2, "0") + "-" + String(d).padStart(2, "0");
    const n = new Date(); let a = n.getFullYear() - y;
    if (n < new Date(n.getFullYear(), m - 1, d)) a--;
    if (a >= 0) { $("age").value = a; evaluate(); }
  };
  ["dd", "mm", "yy"].forEach(id => $(id).addEventListener("input", dob));
  $("mm").addEventListener("blur", () => { const n = PSDate.month($("mm").value); if (n) $("mm").value = PSDate.MON[n - 1]; });
  bmi(); evaluate();
}

document.addEventListener("click", e => {
  const m = e.target.closest(".modal-back.srv"); if (!m) return;
  if (e.target === m || e.target.closest("[data-close]")) m.remove();
});
document.addEventListener("keydown", e => { if (e.key === "Escape") document.querySelectorAll(".modal-back.srv").forEach(m => m.remove()); });
const warnBtn = document.querySelector(".modal-back.srv [data-close]"); if (warnBtn) warnBtn.focus();


document.querySelectorAll("input[data-filter]").forEach(inp => inp.addEventListener("input", () => {
  const q = inp.value.trim().toLowerCase();
  document.querySelectorAll(inp.dataset.filter + " tbody tr").forEach(r => { r.classList.toggle("hidden", q && !r.textContent.toLowerCase().includes(q)); });
}));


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

const sf = document.getElementById("sf");
if (sf) {
  const first = document.getElementById("first"), last = document.getElementById("last");
  [first, last].forEach(i => i.addEventListener("input", () => { document.getElementById("fn").value = (first.value.trim() + " " + last.value.trim()).trim(); }));
}


function openPop(inner, cls) {
  const back = document.createElement("div"); back.className = "bp-back";
  back.innerHTML = '<div class="bp ' + (cls || "") + '" role="dialog" aria-modal="true"><div class="bp-in"><button type="button" class="bp-x" aria-label="Close">&times;</button></div></div>';
  const host = back.querySelector(".bp-in"); host.insertAdjacentHTML("beforeend", inner);
  const close = () => { document.removeEventListener("keydown", onKey); back.classList.add("out"); setTimeout(() => back.remove(), 180); };
  const onKey = e => { if (e.key === "Escape") close(); };
  back.addEventListener("click", e => { if (e.target === back || e.target.closest(".bp-x")) close(); });
  document.addEventListener("keydown", onKey); document.body.appendChild(back);
  back.querySelector(".bp-x").focus(); return host;
}
function otherInstitutions(host) {
  const names = ["Philippine Red Cross - Cagayan de Oro", "Mindanao Regional Blood Center", "Northern Mindanao Blood Center", "J.R. Borja General Hospital"];
  const box = document.createElement("details"); box.className = "inst";
  box.innerHTML = "<summary>View other available institution</summary>";
  const info = document.createElement("p");
  names.forEach((n, i) => {
    const b = document.createElement("button"); b.type = "button"; b.textContent = n;
    b.addEventListener("click", () => {
      info.textContent = i === 0 ? "Stock shown above is for this institution." : "Live stock for " + n + " is not in PulseSync yet. Please contact them directly. ";
      if (i > 0) {
        const a = document.createElement("a"); a.target = "_blank"; a.rel = "noopener"; a.textContent = "Find on map";
        a.href = "https://www.google.com/maps/search/?api=1&query=" + encodeURIComponent(n + " Cagayan de Oro"); info.appendChild(a);
      }
    });
    box.appendChild(b);
  });
  box.appendChild(info); host.appendChild(box);
}
const combo = document.getElementById("combo");
if (combo) {
  const input = document.getElementById("bt"), dd = document.getElementById("bl"), none = dd.querySelector(".dd-none"),
      opts = [...dd.querySelectorAll(".dd-opt")];
  const open = () => { dd.classList.remove("hidden"); input.setAttribute("aria-expanded", "true"); };
  const shut = () => { dd.classList.add("hidden"); input.setAttribute("aria-expanded", "false"); };
  const filter = () => {
    const q = input.value.trim().toLowerCase(); let shown = 0;
    opts.forEach(o => { const ok = !q || o.dataset.t.toLowerCase().startsWith(q); o.classList.toggle("hidden", !ok); if (ok) shown++; });
    none.classList.toggle("hidden", shown > 0);
  };
  input.addEventListener("focus", open); input.addEventListener("click", open);
  input.addEventListener("input", () => { open(); filter(); });
  input.addEventListener("keydown", e => {
    if (e.key === "Enter") { e.preventDefault(); const f = opts.find(o => !o.classList.contains("hidden")); if (f) f.click(); }
    if (e.key === "Escape") shut();
  });
  document.addEventListener("click", e => { if (!combo.contains(e.target)) shut(); });
  dd.querySelector("[data-dd-close]").addEventListener("click", shut);

  opts.forEach(o => o.addEventListener("click", () => {
    const type = o.dataset.t; shut(); input.value = type; filter();
    const PH = '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M22 16.9v3a2 2 0 0 1-2.2 2 19.8 19.8 0 0 1-8.6-3.1 19.5 19.5 0 0 1-6-6A19.8 19.8 0 0 1 2.1 4.2 2 2 0 0 1 4.1 2h3a2 2 0 0 1 2 1.7c.1 1 .4 1.9.7 2.8a2 2 0 0 1-.5 2.1L8 9.9a16 16 0 0 0 6 6l1.3-1.3a2 2 0 0 1 2.1-.4c.9.3 1.8.6 2.8.7a2 2 0 0 1 1.7 2z"/></svg>';
    const ML = '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="2" y="4" width="20" height="16" rx="2"/><path d="M22 7l-10 6L2 7"/></svg>';
    const host = openPop('<div class="st-grid"><div class="st-l"><img src="' + combo.dataset.img + '" alt="Philippine Red Cross - Cagayan de Oro building">' +
        '<h3>Philippine Red Cross - Cagayan de Oro</h3><span class="st-open">Open 24/7</span>' +
        '<p class="st-addr">Capitol Compound, Barangay 27, Cagayan de Oro City</p>' +
        '<p class="st-c">' + PH + '<b>(088) 856-8855 / 0945-793-7888</b></p><p class="st-c">' + ML + '<b>mrbc@redcross.org.ph</b></p></div>' +
        '<div class="st-r"><p class="bp-load">Checking stock&hellip;</p></div></div>', "stock");
    otherInstitutions(host);
    fetch(combo.dataset.stock + "?type=" + encodeURIComponent(type)).then(r => r.json()).then(d => {
      const r = host.querySelector(".st-r");
      if (d.error) { r.innerHTML = '<p class="bp-load"></p>'; r.firstChild.textContent = d.error; return; }
      r.innerHTML = '<div class="st-badge"><span class="st-t"></span><div class="st-n"><b><i></i> Packs</b><small>' + (d.units === 0 ? "Out of stock" : d.low ? "Low stock" : "Available") + '</small></div></div>' +
          '<div class="st-list"></div><p class="st-up">Updated just now</p>' +
          '<a class="btn light st-go" target="_blank" rel="noopener" href="https://www.google.com/maps/search/?api=1&query=Philippine+Red+Cross+Cagayan+de+Oro+Capitol+Compound">Get Directions</a>';
      r.querySelector(".st-t").textContent = d.type; r.querySelector(".st-n i").textContent = d.units;
      const list = r.querySelector(".st-list");
      (d.parts || []).forEach((p, k) => {
        const row = document.createElement("div"); row.style.animationDelay = (k * 80 + 120) + "ms";
        row.innerHTML = "<span></span><b></b>"; row.firstChild.textContent = p.name; row.lastChild.textContent = p.packs + " packs"; list.appendChild(row);
      });
    }).catch(() => { host.querySelector(".st-r").innerHTML = "<p class=\"bp-load\">Could not load stock. Try again.</p>"; });
  }));
  document.querySelectorAll("[data-info]").forEach(a => a.addEventListener("click", e => {
    e.preventDefault(); const t = document.getElementById("t-" + a.dataset.info); if (t) openPop('<div class="bp-text"></div>', "info").querySelector(".bp-text").appendChild(t.content.cloneNode(true));
  }));
}


document.addEventListener("click", e => {
  const el = e.target.closest("[data-blood]"); if (!el || !window.PSBlood || e.defaultPrevented) return;
  const k = el.getBoundingClientRect(), from = { x: k.left + k.width / 2, y: k.top + k.height / 2 };
  if (el.tagName === "A") {
    if (e.ctrlKey || e.metaKey || e.shiftKey || e.button || el.target === "_blank") return;
    e.preventDefault(); PSBlood.go(el.dataset.blood === "burst" ? "burst" : "up", from, () => { location.href = el.href; });
  } else {
    const f = el.form; if (!f) return;
    e.preventDefault(); if (!f.reportValidity()) return;
    const go = () => PSBlood.go("burst", from, () => f.submit());
    if (f.dataset.confirm) askConfirm(f.dataset.confirm).then(ok => { if (ok) go(); }); else go();
  }
});
document.addEventListener("click", e => {
  const t = e.target.closest("[data-um]"), menu = document.querySelector(".um-list");
  if (!menu) return;
  if (t) { const open = menu.classList.toggle("hidden") === false; t.setAttribute("aria-expanded", String(open)); return; }
  if (!e.target.closest(".um")) { menu.classList.add("hidden"); const b = document.querySelector("[data-um]"); if (b) b.setAttribute("aria-expanded", "false"); }
});
document.addEventListener("keydown", e => {
  if (e.key !== "Escape") return;
  const menu = document.querySelector(".um-list"), b = document.querySelector("[data-um]");
  if (menu) menu.classList.add("hidden"); if (b) b.setAttribute("aria-expanded", "false");
});
