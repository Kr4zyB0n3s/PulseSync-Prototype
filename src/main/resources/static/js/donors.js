(function () {
  var root = document.getElementById("dm"); if (!root) return;
  var rows = [].slice.call(root.querySelectorAll(".dr-row")), rec = document.getElementById("rec");
  var q = document.getElementById("dq"), st = document.getElementById("ds"), cnt = document.getElementById("cnt");
  var pn = document.getElementById("pn"), none = document.getElementById("none"), PER = 8, page = 0, shown = [], cur = null;
  var esc = function (s) { return String(s == null ? "" : s).replace(/[&<>"']/g, function (c) { return { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]; }); };
  var or = function (v, d) { return v == null || v === "" ? (d || "—") : v; };

  function apply(resetPage) {
    var t = q.value.trim().toLowerCase(), s = st.value;
    shown = rows.filter(function (r) { return (!s || r.dataset.status === s) && (!t || r.textContent.toLowerCase().indexOf(t) > -1); });
    if (resetPage) page = 0;
    var pages = Math.max(1, Math.ceil(shown.length / PER)); page = Math.min(page, pages - 1);
    rows.forEach(function (r) { r.hidden = true; });
    shown.slice(page * PER, page * PER + PER).forEach(function (r) { r.hidden = false; });
    var a = shown.length ? page * PER + 1 : 0, b = Math.min(shown.length, page * PER + PER);
    cnt.textContent = "(" + a + "-" + b + " of " + shown.length.toLocaleString() + " donors)";
    pn.textContent = (page + 1) + " / " + pages;
    none.hidden = shown.length > 0;
    document.getElementById("pv").disabled = page === 0; document.getElementById("nx").disabled = page >= pages - 1;
  }
  q.addEventListener("input", function () { apply(true); }); st.addEventListener("change", function () { apply(true); });
  document.getElementById("pv").addEventListener("click", function () { page--; apply(); });
  document.getElementById("nx").addEventListener("click", function () { page++; apply(); });

  function bmiLabel(b) { b = +b; return !b ? "" : b < 18.5 ? "Underweight" : b < 25 ? "Normal" : b < 30 ? "Overweight" : "Obese"; }
  function dob(d) { if (!d) return "—"; var p = String(d).slice(0, 10).split("-"); return p[2] + "/" + p[1] + "/" + p[0]; }
  function chk(on, label) { return '<span class="ck ' + (on ? "on" : "") + '"><i>' + (on ? "&#10003;" : "") + '</i>' + label + '</span>'; }

  function show(d) {
    cur = d;
    var ini = (d.full_name || "?").split(/\s+/).map(function (w) { return w[0]; }).slice(0, 2).join("").toUpperCase();
    var del = root.dataset.role === "admin"
      ? '<form method="post" action="' + root.dataset.record + esc(d.id) + '/delete" data-confirm="Delete this donor? This cannot be undone."><button class="pbtn">Delete</button></form>' : "";
    rec.innerHTML =
      '<h3 class="rh">Donor Record: ' + esc(d.full_name) + ' | ' + esc(d.code) + '</h3>' +
      '<h4>Personal Information</h4><div class="pi"><div class="av">' + esc(ini) + '</div>' +
      '<div class="pi-g"><div><small>' + esc(d.full_name) + '</small><b>' + esc(d.code) + '</b></div><div><small>Age</small><b>' + esc(or(d.age)) + '</b></div><div><small>Sex</small><b>' + esc(or(d.sex)) + '</b></div><div><small>Type</small><b>' + esc(or(d.blood_type)) + '</b></div>' +
      '<div class="w2"><small>Date of Birth</small><b>' + esc(dob(d.birth_date)) + '</b></div><div class="w2 cks">' + chk(d.valid_id, "Valid ID") + chk(d.consent, "Consent Form") + '</div></div></div>' +
      '<p class="ln"><b>&#9906;</b> <span>Address: ' + esc(or(d.address)) + '</span></p><p class="ln"><b>&#9990;</b> <span>Contact: ' + esc(or(d.contact)) + '</span></p>' +
      '<h4>Eligibility &amp; Vitals</h4><div class="vt"><div><small>Blood Pressure</small><b>' + esc(or(d.blood_pressure)) + (d.blood_pressure ? " mmHg" : "") + '</b></div><div><small>Pulse</small><b>' + esc(or(d.pulse)) + (d.pulse ? " bpm" : "") + '</b></div>' +
      '<div><small>Body Mass Index</small><b>' + esc(or(d.bmi)) + (d.bmi ? " <em>(" + bmiLabel(d.bmi) + ")</em>" : "") + '</b></div><div><small>Hemoglobin</small><b>' + esc(or(d.hemoglobin)) + (d.hemoglobin ? " g/L" : "") + '</b></div></div>' +
      '<h4>Health Notes</h4><dl class="hn"><dt>Medical History:</dt><dd>' + esc(or(d.medical_history, "None Reported")) + '</dd><dt>Recent Travel (30 Days):</dt><dd>' + esc(or(d.recent_travel, "None")) + '</dd><dt>Medication:</dt><dd>' + esc(or(d.medication, "None")) + '</dd><dt>Vices:</dt><dd>' + esc(or(d.vices, "None")) + '</dd></dl>' +
      '<div class="ra"><button type="button" class="pbtn" id="edit">Edit Record</button>' + del + '</div>';
    document.getElementById("edit").addEventListener("click", edit);
  }

  function edit() {
    var d = cur, f = function (n, label, v, type, extra) { return '<div class="field"><label>' + label + '<input name="' + n + '" type="' + (type || "text") + '" value="' + esc(v == null ? "" : v) + '" ' + (extra || "") + '></label></div>'; };
    var opts = function (list, sel) { return list.map(function (o) { return '<option' + (o === sel ? " selected" : "") + '>' + o + '</option>'; }).join(""); };
    var html = '<form class="edf" method="post" action="' + root.dataset.record + esc(d.id) + '/edit"><h3>Edit Record · ' + esc(d.code) + '</h3><div class="edg">' +
      f("name", "Full name", d.full_name, "text", "required") +
      '<div class="field"><label>Blood type<select name="type">' + opts(window.PS_TYPES || [], d.blood_type) + '</select></label></div>' +
      f("contact", "Contact", d.contact) + f("birth_date", "Date of birth", d.birth_date ? String(d.birth_date).slice(0, 10) : "", "date") +
      '<div class="field"><label>Sex<select name="sex"><option value=""></option>' + opts(["Male", "Female"], d.sex) + '</select></label></div>' + f("address", "Address", d.address) +
      f("blood_pressure", "Blood pressure", d.blood_pressure, "text", 'placeholder="118/78"') + f("pulse", "Pulse (bpm)", d.pulse, "number", 'min="20" max="250"') +
      f("bmi", "BMI", d.bmi, "number", 'step="0.1" min="5" max="80"') + f("hemoglobin", "Hemoglobin (g/L)", d.hemoglobin, "number", 'step="0.1" min="1" max="250"') +
      f("medical_history", "Medical history", d.medical_history) + f("recent_travel", "Recent travel (30 days)", d.recent_travel) + f("medication", "Medication", d.medication) + f("vices", "Vices", d.vices) +
      '</div><div class="edc"><label><input type="checkbox" name="valid_id"' + (d.valid_id ? " checked" : "") + '> Valid ID</label><label><input type="checkbox" name="consent"' + (d.consent ? " checked" : "") + '> Consent form</label></div>' +
      '<div class="acts"><button type="button" class="btn ghost" data-close>Cancel</button><button class="btn">Save changes</button></div></form>';
    var m = document.createElement("div"); m.className = "modal-back srv"; m.innerHTML = '<div class="modal edm" role="dialog" aria-modal="true">' + html + '</div>';
    document.body.appendChild(m); var first = m.querySelector("input"); if (first) first.focus();
  }

  function pick(r) {
    rows.forEach(function (x) { x.classList.toggle("sel", x === r); x.setAttribute("aria-selected", x === r); });
    rec.innerHTML = '<p class="pick">Loading…</p>';
    fetch(root.dataset.record + r.dataset.id + "/record").then(function (x) { return x.ok ? x.json() : Promise.reject(); }).then(show)
      .catch(function () { rec.innerHTML = '<p class="pick">Could not load this record.</p>'; });
  }
  rows.forEach(function (r) { r.addEventListener("click", function () { pick(r); }); });
  apply(true); if (rows.length) pick(rows[0]);
})();
