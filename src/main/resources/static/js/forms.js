(function () {
  "use strict";

  function formatPhone(raw, keepPrefix) {
    raw = String(raw || "").trim();
    if (raw === "" || "+63".indexOf(raw) === 0) return keepPrefix ? "+63" : "";
    var d = raw.replace(/\D/g, "");
    if (raw.charAt(0) === "+" || d.indexOf("63") === 0) d = d.slice(2);
    else if (d.charAt(0) === "0") d = d.slice(1);
    d = d.slice(0, 10);
    if (!d) return keepPrefix ? "+63" : "";
    var out = "+63 " + d.slice(0, 3);
    if (d.length > 3) out += " " + d.slice(3, 6);
    if (d.length > 6) out += " " + d.slice(6, 10);
    return out;
  }
  function maskPhone(inp) {
    var keep = inp.dataset.phone === "keep", before = inp.value, caret = inp.selectionStart;
    var next = formatPhone(before, keep);
    if (next === before) return;
    var atEnd = caret === null || caret >= before.length;
    var left = before.slice(0, caret || 0), d = left.replace(/\D/g, "");
    var skip = (before.trim().charAt(0) === "+" || before.replace(/\D/g, "").indexOf("63") === 0) ? 2 : (d.charAt(0) === "0" ? 1 : 0);
    var want = Math.max(0, d.length - skip) + 2;
    inp.value = next;
    if (atEnd) return;
    var n = 0, pos = next.length;
    for (var k = 0; k < next.length; k++) { if (/\d/.test(next.charAt(k)) && ++n >= want) { pos = k + 1; break; } }
    try { inp.setSelectionRange(pos, pos); } catch (e) { }
  }
  function setupPhone(inp) {
    if (inp.dataset.phoneReady) return; inp.dataset.phoneReady = "1";
    inp.setAttribute("inputmode", "tel"); inp.setAttribute("maxlength", "16"); inp.setAttribute("autocomplete", "tel");
    inp.setAttribute("pattern", "\\+63( \\d{3} \\d{3} \\d{4})?");
    inp.setAttribute("title", "Use the format +63 935 806 5617");
    if (!inp.placeholder) inp.placeholder = "+63 935 806 5617";
    if (inp.value) inp.value = formatPhone(inp.value, inp.dataset.phone === "keep");
    inp.addEventListener("input", function () { maskPhone(inp); });
    inp.addEventListener("blur", function () { maskPhone(inp); });
  }

  var openSel = null;
  function closeSel() {
    if (!openSel) return;
    openSel.list.hidden = true; openSel.btn.setAttribute("aria-expanded", "false"); openSel.wrap.classList.remove("open");
    openSel = null;
  }
  function enhanceSelect(sel) {
    if (sel.dataset.psDone) return; sel.dataset.psDone = "1";
    var wrap = document.createElement("div"); wrap.className = "ps-sel";
    var btn = document.createElement("button"); btn.type = "button"; btn.className = "ps-sel-btn";
    btn.setAttribute("aria-haspopup", "listbox"); btn.setAttribute("aria-expanded", "false");
    var txt = document.createElement("span"); btn.appendChild(txt);
    btn.insertAdjacentHTML("beforeend", '<svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M6 9l6 6 6-6"/></svg>');
    var list = document.createElement("div"); list.className = "ps-sel-list"; list.setAttribute("role", "listbox"); list.hidden = true;
    var lab = sel.id && document.querySelector('label[for="' + sel.id + '"]');
    if (lab) { if (!lab.id) lab.id = sel.id + "-lbl"; btn.setAttribute("aria-labelledby", lab.id); lab.addEventListener("click", function (e) { e.preventDefault(); btn.focus(); }); } else if (sel.getAttribute("aria-label")) btn.setAttribute("aria-label", sel.getAttribute("aria-label"));

    sel.parentNode.insertBefore(wrap, sel); wrap.appendChild(sel); wrap.appendChild(btn); wrap.appendChild(list);
    sel.classList.add("ps-native"); sel.tabIndex = -1; sel.setAttribute("aria-hidden", "true");

    var items = [], active = -1;
    function build() {
      list.innerHTML = ""; items = [];
      [].forEach.call(sel.options, function (o, k) {
        var b = document.createElement("button"); b.type = "button"; b.className = "ps-opt"; b.setAttribute("role", "option");
        b.textContent = o.value === "" && o.textContent.trim() !== "" ? o.textContent : (o.textContent || o.value); b.dataset.i = k;
        list.appendChild(b); items.push(b);
      });
    }
    function sync() {
      var o = sel.options[sel.selectedIndex];
      txt.textContent = o ? (o.textContent || o.value) : ""; wrap.classList.toggle("empty", !sel.value);
      items.forEach(function (b, k) { var on = k === sel.selectedIndex; b.classList.toggle("on", on); b.setAttribute("aria-selected", on); });
    }
    function place() {
      var r = btn.getBoundingClientRect(), room = window.innerHeight - r.bottom - 12, need = Math.min(list.scrollHeight, 256);
      var up = room < need && r.top > room;
      list.style.left = r.left + "px"; list.style.width = r.width + "px";
      list.style.maxHeight = Math.max(120, Math.min(256, (up ? r.top : room) - 8)) + "px";
      if (up) { list.style.top = "auto"; list.style.bottom = (window.innerHeight - r.top + 6) + "px"; }
      else { list.style.bottom = "auto"; list.style.top = (r.bottom + 6) + "px"; }
    }
    function setActive(k) {
      if (!items.length) return; active = (k + items.length) % items.length;
      items.forEach(function (b, n) { b.classList.toggle("act", n === active); });
      items[active].scrollIntoView({ block: "nearest" });
    }
    function open() {
      if (sel.disabled) return; closeSel(); build(); sync(); list.hidden = false; place();
      btn.setAttribute("aria-expanded", "true"); wrap.classList.add("open"); openSel = { wrap: wrap, btn: btn, list: list };
      setActive(sel.selectedIndex < 0 ? 0 : sel.selectedIndex);
    }
    function choose(k) {
      sel.selectedIndex = k; closeSel(); sync(); btn.focus();
      sel.dispatchEvent(new Event("input", { bubbles: true })); sel.dispatchEvent(new Event("change", { bubbles: true }));
    }
    btn.addEventListener("click", function () { if (openSel && openSel.btn === btn) closeSel(); else open(); });
    list.addEventListener("click", function (e) { var b = e.target.closest(".ps-opt"); if (b) choose(+b.dataset.i); });
    btn.addEventListener("keydown", function (e) {
      var isOpen = openSel && openSel.btn === btn;
      if (e.key === "ArrowDown" || e.key === "ArrowUp") { e.preventDefault(); if (!isOpen) open(); else setActive(active + (e.key === "ArrowDown" ? 1 : -1)); }
      else if ((e.key === "Enter" || e.key === " ") && isOpen) { e.preventDefault(); e.stopPropagation(); choose(active); }
      else if (e.key === "Escape" && isOpen) { e.preventDefault(); e.stopPropagation(); closeSel(); }
      else if (e.key === "Tab") closeSel();
      else if (e.key.length === 1 && /\S/.test(e.key)) {
        var ch = e.key.toLowerCase(), n = items.length ? items : (build(), items);
        for (var s = 1; s <= n.length; s++) { var k = (sel.selectedIndex + s) % n.length; if (n[k].textContent.toLowerCase().indexOf(ch) === 0) { sel.selectedIndex = k; sync(); sel.dispatchEvent(new Event("change", { bubbles: true })); break; } }
      }
    });
    sel.addEventListener("change", sync); sel.addEventListener("input", sync);
    if (sel.form) sel.form.addEventListener("reset", function () { setTimeout(sync, 0); });
    build(); sync();
  }
  document.addEventListener("mousedown", function (e) { if (openSel && !openSel.wrap.contains(e.target)) closeSel(); });
  window.addEventListener("resize", closeSel);
  window.addEventListener("scroll", function (e) { if (openSel && !openSel.list.contains(e.target)) closeSel(); }, true);

  document.addEventListener("keydown", function (e) {
    if (e.key !== "Enter" || e.defaultPrevented || e.isComposing) return;
    var t = e.target; if (!t || t.tagName !== "INPUT") return;
    var type = (t.type || "").toLowerCase();
    if (type === "submit" || type === "button" || type === "checkbox" || type === "radio" || type === "reset") return;
    var f = t.form; if (!f || !f.hasAttribute("data-no-enter")) return;
    e.preventDefault();
    var fields = [].filter.call(f.querySelectorAll("input,textarea,button.ps-sel-btn"), function (el) {
      if (el.disabled || el.readOnly || el.offsetParent === null || el.classList.contains("dt-n")) return false;
      if (el.tagName === "INPUT") return !/^(hidden|submit|button|reset|checkbox|radio)$/.test(el.type);
      return true;
    });
    var k = fields.indexOf(t); if (k > -1 && fields[k + 1]) fields[k + 1].focus();
  }, true);

  document.addEventListener("submit", function (e) {
    var f = e.target; if (!f || !f.hasAttribute || !f.hasAttribute("data-no-enter") || e.defaultPrevented) return;
    if (f.dataset.sent === "1") { e.preventDefault(); return; }
    f.dataset.sent = "1";
    setTimeout(function () { f.querySelectorAll("button:not([type=button]):not([type=reset]),input[type=submit]").forEach(function (b) { b.disabled = true; }); }, 0);
  });
  window.addEventListener("pageshow", function () {
    document.querySelectorAll("form[data-no-enter]").forEach(function (f) {
      f.dataset.sent = ""; f.querySelectorAll("button[disabled]").forEach(function (b) { b.disabled = false; });
    });
  });

  /* ---- show / hide password ---- */
  var EYE = '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M1 12s4-7 11-7 11 7 11 7-4 7-11 7S1 12 1 12z"/><circle cx="12" cy="12" r="3"/></svg>';
  var EYE_OFF = '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M17.9 17.9A10.9 10.9 0 0 1 12 19C5 19 1 12 1 12a18.7 18.7 0 0 1 5.1-5.9M9.9 4.2A9.8 9.8 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.2 3.2M14.1 14.1a3 3 0 1 1-4.2-4.2"/><path d="M1 1l22 22"/></svg>';
  function setupPassword(inp) {
    if (inp.dataset.pwReady) return; inp.dataset.pwReady = "1";
    var wrap = document.createElement("div"); wrap.className = "pw";
    var btn = document.createElement("button"); btn.type = "button"; btn.className = "pw-t"; btn.innerHTML = EYE;
    btn.setAttribute("aria-label", "Show password"); btn.setAttribute("aria-pressed", "false"); btn.title = "Show password";
    inp.parentNode.insertBefore(wrap, inp); wrap.appendChild(inp); wrap.appendChild(btn);
    btn.addEventListener("click", function () {
      var show = inp.type === "password", pos = inp.selectionStart;
      inp.type = show ? "text" : "password"; btn.innerHTML = show ? EYE_OFF : EYE;
      var l = show ? "Hide password" : "Show password"; btn.setAttribute("aria-label", l); btn.title = l; btn.setAttribute("aria-pressed", String(show));
      inp.focus(); try { inp.setSelectionRange(pos, pos); } catch (e) { }
    });
  }

  /* ---- dates typed and shown as DD-MMM-YYYY (the form still submits ISO yyyy-mm-dd) ---- */
  function setupDate(inp) {
    if (inp.dataset.dateReady || !window.PSDate) return; inp.dataset.dateReady = "1";
    var wrap = document.createElement("div"); wrap.className = "dt";
    var hid = document.createElement("input"); hid.type = "hidden"; hid.name = inp.name; inp.removeAttribute("name"); inp._hid = hid;
    var nat = document.createElement("input"); nat.type = "date"; nat.className = "dt-n"; nat.tabIndex = -1; nat.setAttribute("aria-hidden", "true");
    var btn = document.createElement("button"); btn.type = "button"; btn.className = "dt-b"; btn.setAttribute("aria-label", "Pick a date");
    btn.innerHTML = '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="3" y="4" width="18" height="18" rx="2"/><path d="M16 2v4M8 2v4M3 10h18"/></svg>';
    inp.type = "text"; inp.setAttribute("autocomplete", "off"); inp.setAttribute("maxlength", "11"); inp.placeholder = "DD-MMM-YYYY";
    inp.setAttribute("title", "Use the format DD-MMM-YYYY, e.g. 15-Dec-2026");
    inp.parentNode.insertBefore(wrap, inp); wrap.appendChild(inp); wrap.appendChild(hid); wrap.appendChild(nat); wrap.appendChild(btn);
    var iso = PSDate.parse(inp.value); hid.value = iso; if (iso) inp.value = PSDate.fmt(iso);
    function commit() {
      var v = PSDate.parse(inp.value); hid.value = v; if (v) inp.value = PSDate.fmt(v);
      inp.setCustomValidity(inp.value.trim() && !v ? "Use the format DD-MMM-YYYY, e.g. 15-Dec-2026" : "");
    }
    inp.addEventListener("change", commit); inp.addEventListener("blur", commit);
    inp.addEventListener("input", function () { var v = PSDate.parse(inp.value); hid.value = v; inp.setCustomValidity(""); });
    nat.addEventListener("change", function () { if (nat.value) PSDate.set(inp, nat.value); });
    btn.addEventListener("click", function () {
      if (inp.disabled) return;
      nat.value = hid.value || ""; if (inp.dataset.max === "today") nat.max = PSDate.today(); else nat.removeAttribute("max");
      try { nat.showPicker(); } catch (e) { inp.focus(); }
    });
  }

  /* ---- mouse wheel starts a vitals box at its normal value, then nudges it ---- */
  document.addEventListener("wheel", function (e) {
    var t = e.target;
    if (!t || t.tagName !== "INPUT" || t.type !== "number" || !t.hasAttribute("data-normal") || t.readOnly || t.disabled || e.ctrlKey || !e.deltaY) return;
    var empty = t.value === "";
    if (empty && e.deltaY > 0) return;                       // scrolling down over an empty box just scrolls the page
    if (!empty && document.activeElement !== t) return;      // a filled box only reacts once it has focus
    e.preventDefault();
    var step = parseFloat(t.step) || 1, dec = (String(t.step).split(".")[1] || "").length;
    var v = empty ? parseFloat(t.dataset.normal) : parseFloat(t.value) + (e.deltaY < 0 ? step : -step);
    if (t.min !== "") v = Math.max(v, parseFloat(t.min)); if (t.max !== "") v = Math.min(v, parseFloat(t.max));
    t.value = v.toFixed(dec);
    if (empty) t.focus();
    t.dispatchEvent(new Event("input", { bubbles: true }));
  }, { passive: false });

  function enhance(root) {
    root = root || document;
    [].forEach.call(root.querySelectorAll("input[type=password]"), setupPassword);
    [].forEach.call(root.querySelectorAll("input[data-date]"), setupDate);
    [].forEach.call(root.querySelectorAll("input[data-phone]"), setupPhone);
    [].forEach.call(root.querySelectorAll("select[data-pill]"), enhanceSelect);
  }
  window.PSForms = { enhance: enhance, formatPhone: formatPhone };
  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", function () { enhance(); }); else enhance();
})();
