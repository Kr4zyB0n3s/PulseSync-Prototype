(function () {
  var root = document.getElementById("dm"); if (!root) return;
  var rows = [].slice.call(root.querySelectorAll(".dr-row")), rec = document.getElementById("rec");
  var q = document.getElementById("dq"), st = document.getElementById("ds"), cnt = document.getElementById("cnt");
  var pn = document.getElementById("pn"), none = document.getElementById("none"), PER = 8, page = 0, shown = [], cur = null;
  var esc = function (s) { return String(s == null ? "" : s).replace(/[&<>"']/g, function (c) { return { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]; }); };
  var or = function (v, d) { return v == null || v === "" ? (d || "—") : v; };

  function apply(resetPage) {
    var t = q.value.trim().toLowerCase(), s = st.value;
    shown = rows.filter(function (r) { return (!s || r.dataset.status === s || r.dataset.ver === s) && (!t || r.textContent.toLowerCase().indexOf(t) > -1); });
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


  function extra(d) {
    var cell = function (label, v, unit) { return '<div><small>' + label + '</small><b>' + esc(or(v)) + (v != null && v !== "" && unit ? " " + unit : "") + '</b></div>'; };
    var hist = (d.history || []).map(function (h) { return '<tr><td>' + esc(dob(h.donated_on)) + '</td><td>' + esc(or(h.blood_type)) + '</td><td>' + esc(or(h.units)) + '</td></tr>'; }).join("");
    var next = d.next_eligible ? '<span class="nx ' + (d.status === "Eligible" ? "ok" : "") + '">' + esc(d.status === "Eligible" ? "Eligible now" : dob(d.next_eligible)) + '</span>' : "—";
    return '<h4>Additional Information</h4><div class="dx">' +
      cell("Height", d.height, "cm") + cell("Weight", d.weight, "kg") + cell("Temperature", d.temperature, "\u00B0C") +
      cell("BMI", d.bmi ? d.bmi + " (" + bmiLabel(d.bmi) + ")" : null) + cell("Total Donations", d.total_donations) + cell("Total Units", d.total_units) + cell("Last Donation", d.last_donation ? dob(d.last_donation) : null) +
      '<div class="w2"><small>Next Eligible Date</small><b>' + next + '</b></div></div>' +
      '<h4>Donation History</h4>' + (hist ? '<table class="dx-t"><thead><tr><th>Date</th><th>Type</th><th>Units</th></tr></thead><tbody>' + hist + '</tbody></table>' : '<p class="dx-none">No donations recorded yet.</p>');
  }

  function vitals(d) {
    var ver = d.verification || "For Testing", opt = function (v) { return "<option" + (v === ver ? " selected" : "") + ">" + v + "</option>"; };
    var cell = function (l, v) { return "<div><small>" + l + "</small><b>" + esc(or(v)) + "</b></div>"; };
    return '<form class="vf" method="post" action="' + root.dataset.record + encodeURIComponent(d.id) + '/verify"><label>Verification <select name="status" onchange="this.form.submit()">' + opt("Verified") + opt("For Testing") + '</select></label></form>' +
      '<p>' + chk(d.valid_id, "Valid ID") + " " + chk(d.consent, "Consent Form") + '</p><h4>Eligibility &amp; Vitals</h4><div class="dx">' +
      cell("Blood Pressure", d.bp_systolic ? d.bp_systolic + "/" + d.bp_diastolic + " mmHg" : null) + cell("Pulse", d.pulse_rate ? d.pulse_rate + " bpm" : null) +
      cell("Body Mass Index", d.bmi ? d.bmi + " (" + bmiLabel(d.bmi) + ")" : null) + cell("Hemoglobin", d.hemoglobin ? d.hemoglobin + " g/L" : null) + "</div>";
  }

  function show(d) {
    cur = d;
    var ini = (d.full_name || "?").split(/\s+/).map(function (w) { return w[0]; }).slice(0, 2).join("").toUpperCase();
    var del = root.dataset.role === "admin"
      ? '<form method="post" action="' + root.dataset.record + encodeURIComponent(d.id) + '/delete" data-confirm="Delete this donor? This cannot be undone."><button class="pbtn">Delete</button></form>' : "";
    rec.innerHTML =
      '<h3 class="rh">Donor Record: ' + esc(d.full_name) + ' | ' + esc(d.code) + '</h3>' +
      '<h4>Personal Information</h4><div class="pi"><div class="av">' + esc(ini) + '</div>' +
      '<div class="pi-g"><div><small>' + esc(d.full_name) + '</small><b>' + esc(d.code) + '</b></div><div><small>Age</small><b>' + esc(or(d.age != null ? d.age : d.age_recorded)) + '</b></div><div><small>Sex</small><b>' + esc(or(d.sex)) + '</b></div><div><small>Type</small><b>' + esc(or(d.blood_type)) + '</b></div>' +
      '<div class="w2"><small>Date of Birth</small><b>' + esc(dob(d.birth_date)) + '</b></div></div></div>' +
      '<p class="ln"><b>&#9906;</b> <span>Address: ' + esc(or(d.address)) + '</span></p><p class="ln"><b>&#9990;</b> <span>Contact: ' + esc(or(d.contact)) + '</span></p>' +
      vitals(d) +
      '<h4>Health Notes</h4><dl class="hn"><dt>Medical History:</dt><dd>' + esc(or(d.medical_history, "None Reported")) + '</dd><dt>Recent Travel (30 Days):</dt><dd>' + esc(or(d.recent_travel, "None")) + '</dd><dt>Medication:</dt><dd>' + esc(or(d.medication, "None")) + '</dd><dt>Vices:</dt><dd>' + esc(or(d.vices, "None")) + '</dd><dt>Remarks:</dt><dd>' + esc(or(d.remarks, "None")) + '</dd></dl>' +
      extra(d) +
      '<div class="ra"><button type="button" class="pbtn" id="edit">Edit Record</button><a class="pbtn" href="' + root.dataset.record.replace(/donors\/$/, "record") + '?donor=' + encodeURIComponent(d.id) + '">Add Record</a>' + del + '</div>';
    document.getElementById("edit").addEventListener("click", edit);
  }

  function edit() {
    var d = cur, f = function (n, label, v, type, extra) { return '<div class="field"><label>' + label + '<input name="' + n + '" type="' + (type || "text") + '" value="' + esc(v == null ? "" : v) + '" ' + (extra || "") + '></label></div>'; };
    var opts = function (list, sel) { return list.map(function (o) { return '<option' + (o === sel ? " selected" : "") + '>' + o + '</option>'; }).join(""); };
    var html = '<form class="edf" data-no-enter method="post" action="' + root.dataset.record + encodeURIComponent(d.id) + '/edit"><h3>Edit Record · ' + esc(d.code) + '</h3><div class="edg">' +
      f("firstName", "First name", d.first_name, "text", "required") + f("middleName", "Middle name", d.middle_name) + f("lastName", "Last name", d.last_name, "text", "required") +
      '<div class="field"><label>Blood type<select name="type" data-pill>' + opts(window.PS_TYPES || [], d.blood_type) + '</select></label></div>' +
      f("contact", "Contact", d.contact, "text", "data-phone") + f("birth_date", "Date of birth", d.birth_date ? String(d.birth_date).slice(0, 10) : "", "date") +
      '<div class="field"><label>Sex<select name="sex" data-pill>' + opts(["Male", "Female"], d.sex) + '</select></label></div>' + f("address", "Address", d.address) +
      f("height", "Height (cm)", d.height, "number", 'step="0.1" min="30" max="260"') + f("weight", "Weight (kg)", d.weight, "number", 'step="0.1" min="5" max="400"') + f("temperature", "Temperature (\u00B0C)", d.temperature, "number", 'step="0.1" min="30" max="45"') +
      f("medical_history", "Medical history", d.medical_history) + f("recent_travel", "Recent travel (30 days)", d.recent_travel) + f("medication", "Medication", d.medication) +
      f("vices", "Vices", d.vices) + f("remarks", "Remarks / Notes", d.remarks) + f("bp_systolic", "Systolic BP", d.bp_systolic, "number") + f("bp_diastolic", "Diastolic BP", d.bp_diastolic, "number") +
      f("pulse_rate", "Pulse rate", d.pulse_rate, "number") + f("hemoglobin", "Hemoglobin (g/L)", d.hemoglobin, "number", 'step="0.1"') +
      '<div class="field"><label>Valid ID<select name="valid_id">' + opts(["Yes", "No"], d.valid_id ? "Yes" : "No") + '</select></label></div>' +
      '<div class="field"><label>Consent form<select name="consent">' + opts(["Yes", "No"], d.consent ? "Yes" : "No") + '</select></label></div>' +
      '</div><div class="acts"><button type="button" class="btn ghost" data-close>Cancel</button><button class="btn">Save changes</button></div></form>';
    var m = document.createElement("div"); m.className = "modal-back srv"; m.innerHTML = '<div class="modal edm" role="dialog" aria-modal="true">' + html + '</div>';
    document.body.appendChild(m); if (window.PSForms) PSForms.enhance(m); var first = m.querySelector("input"); if (first) first.focus();
  }

  function pick(r) {
    rows.forEach(function (x) { x.classList.toggle("sel", x === r); x.setAttribute("aria-selected", x === r); });
    rec.innerHTML = '<p class="pick">Loading…</p>';
    fetch(root.dataset.record + encodeURIComponent(r.dataset.id) + "/record").then(function (x) { return x.ok ? x.json() : Promise.reject(); }).then(show)
      .catch(function () { rec.innerHTML = '<p class="pick">Could not load this record.</p>'; });
  }
  rows.forEach(function (r) { r.addEventListener("click", function () { pick(r); }); });
  apply(true); if (rows.length) pick(rows[0]);
})();
