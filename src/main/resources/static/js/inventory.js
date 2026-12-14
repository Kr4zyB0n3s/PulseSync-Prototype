(function () {
  var box = document.getElementById("trend"); if (!box) return;
  var pts = []; try { pts = JSON.parse(box.dataset.pts || "[]"); } catch (e) { }
  if (!pts.length) { box.innerHTML = '<p class="nodata">No donation or dispatch history yet.</p>'; return; }
  var W = 640, H = 200, L = 40, R = 16, T = 12, B = 26;
  var max = Math.max(5, Math.max.apply(null, pts.map(function (p) { return Math.max(p.d, p.s); })));
  var step = Math.ceil(max / 3), top = step * 3;
  var fmt = function (v) { return v >= 1000 ? (+(v / 1000).toFixed(1)) + "k" : String(v); };
  var x = function (i) { return L + (pts.length === 1 ? (W - L - R) / 2 : i * (W - L - R) / (pts.length - 1)); };
  var y = function (v) { return T + (H - T - B) * (1 - v / top); };
  var lo = T, hi = H - B, clamp = function (v) { return Math.max(lo, Math.min(hi, v)); };
  var curve = function (key) {
    var P = pts.map(function (p, i) { return [x(i), y(p[key])]; });
    var d = "M" + P[0][0].toFixed(1) + " " + P[0][1].toFixed(1);
    for (var i = 0; i < P.length - 1; i++) {
      var a = P[i - 1] || P[i], b = P[i], c = P[i + 1], e = P[i + 2] || c;
      d += " C" + (b[0] + (c[0] - a[0]) / 6).toFixed(1) + " " + clamp(b[1] + (c[1] - a[1]) / 6).toFixed(1) + " " +
        (c[0] - (e[0] - b[0]) / 6).toFixed(1) + " " + clamp(c[1] - (e[1] - b[1]) / 6).toFixed(1) + " " + c[0].toFixed(1) + " " + c[1].toFixed(1);
    }
    return d;
  };
  var grid = '<line x1="' + L + '" x2="' + (W - R) + '" y1="' + y(0) + '" y2="' + y(0) + '" class="gl"/>', i;
  for (i = 1; i <= 3; i++) {
    var v = i * step;
    grid += '<line x1="' + L + '" x2="' + (W - R) + '" y1="' + y(v) + '" y2="' + y(v) + '" class="gl"/><text x="' + (L - 8) + '" y="' + (y(v) + 4) + '" text-anchor="end" class="tx">' + fmt(v) + '</text>';
  }
  var xl = pts.map(function (p, k) { return '<text x="' + x(k) + '" y="' + (H - 6) + '" text-anchor="middle" class="tx">' + p.l + '</text>'; }).join("");
  var hits = function (key) { return pts.map(function (p, k) { return '<circle cx="' + x(k) + '" cy="' + y(p[key]) + '" r="7" class="hit"><title>' + p.l + ': ' + p[key] + ' units</title></circle>'; }).join(""); };
  box.innerHTML = '<div class="lg"><span><i class="a"></i>Donations</span><span><i class="b"></i>Dispatched</span></div>' +
    '<svg viewBox="0 0 ' + W + ' ' + H + '" role="img" aria-label="Donations versus dispatched units for the last six months">' + grid + xl +
    '<path d="' + curve("s") + '" class="ln b" pathLength="1"/><path d="' + curve("d") + '" class="ln a" pathLength="1"/>' + hits("s") + hits("d") + '</svg>';
})();
