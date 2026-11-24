(function () {
  var box = document.getElementById("trend"); if (!box) return;
  var pts = []; try { pts = JSON.parse(box.dataset.pts || "[]"); } catch (e) { }
  if (!pts.length) { box.innerHTML = '<p class="nodata">No donation or dispatch history yet.</p>'; return; }
  var W = 640, H = 190, L = 40, R = 14, T = 14, B = 26;
  var max = Math.max(5, Math.max.apply(null, pts.map(function (p) { return Math.max(p.d, p.s); })));
  var step = Math.ceil(max / 3), top = step * 3;
  var x = function (i) { return L + (pts.length === 1 ? (W - L - R) / 2 : i * (W - L - R) / (pts.length - 1)); };
  var y = function (v) { return T + (H - T - B) * (1 - v / top); };
  var line = function (key) { return pts.map(function (p, i) { return (i ? "L" : "M") + x(i).toFixed(1) + " " + y(p[key]).toFixed(1); }).join(" "); };
  var grid = "", i;
  for (i = 0; i <= 3; i++) {
    var v = i * step;
    grid += '<line x1="' + L + '" x2="' + (W - R) + '" y1="' + y(v) + '" y2="' + y(v) + '" class="gl"/><text x="' + (L - 8) + '" y="' + (y(v) + 3) + '" text-anchor="end" class="tx">' + v + '</text>';
  }
  var xl = pts.map(function (p, k) { return '<text x="' + x(k) + '" y="' + (H - 6) + '" text-anchor="middle" class="tx">' + p.l + '</text>'; }).join("");
  var dots = function (key, cls) { return pts.map(function (p, k) { return '<circle cx="' + x(k) + '" cy="' + y(p[key]) + '" r="3.2" class="' + cls + '"><title>' + p.l + ': ' + p[key] + ' units</title></circle>'; }).join(""); };
  box.innerHTML = '<div class="lg"><span><i class="a"></i>Donations</span><span><i class="b"></i>Dispatched</span></div>' +
    '<svg viewBox="0 0 ' + W + ' ' + H + '" role="img" aria-label="Donations versus dispatched units for the last six months">' + grid + xl +
    '<path d="' + line("s") + '" class="ln b" pathLength="1"/><path d="' + line("d") + '" class="ln a" pathLength="1"/>' + dots("s", "pt b") + dots("d", "pt a") + '</svg>';
})();
