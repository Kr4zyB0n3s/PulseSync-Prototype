/* Shared date helpers: every date the app shows or accepts is DD-MMM-YYYY (e.g. 15-Dec-2026). */
(function () {
  "use strict";
  var MON = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];
  var pad = function (n) { return (n < 10 ? "0" : "") + n; };

  function month(v) {
    v = String(v == null ? "" : v).trim().toLowerCase(); if (!v) return 0;
    if (/^\d{1,2}$/.test(v)) { var n = +v; return n >= 1 && n <= 12 ? n : 0; }
    for (var i = 0; i < 12; i++) if (v.slice(0, 3) === MON[i].toLowerCase()) return i + 1;
    return 0;
  }
  function valid(y, m, d) { var t = new Date(y, m - 1, d); return t.getFullYear() === y && t.getMonth() === m - 1 && t.getDate() === d; }
  /** "2026-12-15" (or a timestamp starting with it) -> "15-Dec-2026" */
  function fmt(iso) {
    var m = /^(\d{4})-(\d{2})-(\d{2})/.exec(String(iso || "")); if (!m) return "";
    return m[3] + "-" + MON[+m[2] - 1] + "-" + m[1];
  }
  /** "15-Dec-2026", "15/12/2026", "15-12-2026" or "2026-12-15" -> "2026-12-15" ("" when not a real date) */
  function parse(str) {
    str = String(str || "").trim(); var m, y, mo, d;
    if ((m = /^(\d{4})-(\d{1,2})-(\d{1,2})$/.exec(str))) { y = +m[1]; mo = +m[2]; d = +m[3]; }
    else if ((m = /^(\d{1,2})[-\/. ]([A-Za-z]{3,9}|\d{1,2})[-\/. ](\d{4})$/.exec(str))) { d = +m[1]; mo = month(m[2]); y = +m[3]; }
    else return "";
    return mo && valid(y, mo, d) ? y + "-" + pad(mo) + "-" + pad(d) : "";
  }
  function today(plusDays) { var t = new Date(); t.setDate(t.getDate() + (plusDays || 0)); return t.getFullYear() + "-" + pad(t.getMonth() + 1) + "-" + pad(t.getDate()); }
  function stamp(t) { t = t || new Date(); var h = t.getHours() % 12 || 12; return pad(t.getDate()) + "-" + MON[t.getMonth()] + "-" + t.getFullYear() + ", " + pad(h) + ":" + pad(t.getMinutes()) + " " + (t.getHours() < 12 ? "AM" : "PM"); }

  window.PSDate = { MON: MON, month: month, fmt: fmt, parse: parse, today: today, stamp: stamp,
    get: function (inp) { return inp && inp._hid ? inp._hid.value : parse(inp && inp.value); },
    set: function (inp, iso) {
      if (!inp) return; inp.value = fmt(iso); if (inp._hid) inp._hid.value = iso || ""; inp.setCustomValidity("");
      inp.dispatchEvent(new Event("input", { bubbles: true })); inp.dispatchEvent(new Event("change", { bubbles: true }));
    } };
})();
