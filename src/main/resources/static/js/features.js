(function () {
  var rec = document.getElementById("rec");
  if (rec && rec.dataset.record) {
    var el = function (id) { return document.getElementById(id); };
    var set = function (id, v) { el(id).value = v == null ? "" : v; el(id).dispatchEvent(new Event("input", { bubbles: true })); el(id).dispatchEvent(new Event("change", { bubbles: true })); };
    ["fn", "mn", "ln"].forEach(function (id) { el(id).addEventListener("input", function (e) { if (e.isTrusted) el("did").value = ""; }); });
    rec.addEventListener("reset", function () { el("did").value = ""; });
    el("don").addEventListener("change", function () {
      var iso = PSDate.get(el("don")), d = new Date(iso + "T00:00:00Z"); if (!iso || isNaN(d)) return;
      d.setUTCDate(d.getUTCDate() + 35); PSDate.set(el("exp"), d.toISOString().slice(0, 10));
    });
    // Editing: a new blood unit is only added when the box is ticked; ticking it fills in sensible defaults.
    var au = el("addUnit");
    if (au) {
      var post = rec.querySelector(".post"), pf = [].slice.call(post.querySelectorAll("input,select")).filter(function (n) { return n.type !== "hidden"; });
      var sync = function () {
        post.classList.toggle("off", !au.checked);
        pf.forEach(function (n) { n.disabled = !au.checked; });
        if (!au.checked) return;
        if (!PSDate.get(el("don"))) { PSDate.set(el("don"), PSDate.today()); }
        if (!el("vol").value) el("vol").value = 450;
        el("dst").dispatchEvent(new Event("change", { bubbles: true }));
      };
      au.addEventListener("change", sync); sync();
    }
    if (rec.classList.contains("editing")) rec.querySelectorAll("[required]").forEach(function (n) { if (["fn", "ln", "bt"].indexOf(n.id) < 0) n.required = false; });
    var add = el("addDonor");
    if (add) add.addEventListener("click", function (e) {
      var miss = [["fn", "first name"], ["ln", "last name"], ["bt", "blood type"], ["sex", "sex"], ["bd", "date of birth"], ["ad", "address"]]
        .filter(function (x) { return !el(x[0]).value.trim(); }).map(function (x) { return x[1]; });
      if (!miss.length) return;
      e.preventDefault();
      var m = document.createElement("div"); m.className = "modal-back srv";
      m.innerHTML = '<div class="modal" role="alertdialog"><span class="ico bad">!</span><p></p><div class="acts"><button type="button" class="btn ghost sm" data-close>Close</button></div></div>';
      m.querySelector("p").textContent = "To add a donor, fill in: " + miss.join(", ") + ".";
      document.body.appendChild(m);
    });
    if (rec.dataset.prefill) fetch(rec.dataset.record + encodeURIComponent(rec.dataset.prefill) + "/record")
      .then(function (r) { return r.json(); }).then(function (d) {
        if (!d.id) return;
        set("fn", d.first_name); set("mn", d.middle_name); set("ln", d.last_name); set("ct", d.contact || "+63");
        set("sex", d.sex); set("bt", d.blood_type); set("ad", d.address);
        if (d.birth_date) { var p = String(d.birth_date).slice(0, 10).split("-"); set("dd", p[2]); set("mm", PSDate.MON[+p[1] - 1]); set("yy", p[0]); }
        el("did").value = d.id;
        if (!rec.classList.contains("editing")) return;
        var put = function (sel, v) { var n = rec.querySelector(sel); if (v == null || v === "") return; n.value = v; n.dispatchEvent(new Event("input", { bubbles: true })); };
        put("#age", d.age != null ? d.age : d.age_recorded); put(".sys", d.bp_systolic); put(".dia", d.bp_diastolic); put(".pul", d.pulse_rate);
        put("#tp", d.temperature); put("#ht", d.height); put("#wt", d.weight); put("#hb", d.hemoglobin); put("#rm", d.remarks);
        el("vid").checked = !!d.valid_id; el("con").checked = !!d.consent;
        [["medicalHistory", d.medical_history], ["recentTravel", d.recent_travel], ["medication", d.medication], ["vices", d.vices]].forEach(function (x) {
          if (!x[1]) return; var t = rec.querySelector('[name="' + x[0] + '"]'); t.value = x[1]; t.classList.remove("hidden"); t.previousElementSibling.setAttribute("aria-expanded", "true");
        });
        el("vid").dispatchEvent(new Event("change", { bubbles: true }));
        el("prefilled").value = "1";   // the saved record is in the form, so the server can trust what it receives
      }).catch(function () { });
  }

  var dir = document.querySelector(".udir"); if (!dir) return;
  var all = window.PS_UNITS || [], page = 0, cur = null, PER = 5;
  var q = document.getElementById("uq"), type = document.getElementById("ut"), list = document.getElementById("ul"), detail = document.getElementById("ud");
  function node(tag, text, cls) { var n = document.createElement(tag); if (text != null) n.textContent = text; if (cls) n.className = cls; return n; }
  function draw() {
    var t = q.value.trim().toLowerCase();
    var shown = all.filter(function (u) { return (!type.value || u.type === type.value) && (u.code + " " + u.donor + " " + u.bag).toLowerCase().indexOf(t) > -1; });
    var pages = Math.max(1, Math.ceil(shown.length / PER)); page = Math.max(0, Math.min(page, pages - 1));
    var part = shown.slice(page * PER, page * PER + PER);
    document.getElementById("uc").textContent = "Unit List (" + (shown.length ? page * PER + 1 : 0) + "-" + (page * PER + part.length) + " of " + shown.length + " blood units)";
    document.getElementById("upn").textContent = (page + 1) + " / " + pages;
    list.textContent = "";
    part.forEach(function (u) {
      var b = node("button", null, "ud-row" + (u === cur ? " sel" : "")); b.type = "button";
      [u.code, u.donor || "—", u.type].forEach(function (v) { b.appendChild(node("span", v)); });
      var s = node("span", u.status); s.appendChild(node("i", null, "ud-dot " + u.status)); b.appendChild(s);
      b.addEventListener("click", function () { cur = u; draw(); show(u); });
      list.appendChild(b);
    });
  }
  function show(u) {
    detail.textContent = "";
    detail.appendChild(node("h2", u.code + "  ·  " + u.type + "  ·  " + u.status));
    var g = node("dl", null, "ud-g");
    [["Donor ID", u.donor || "—"], ["Volume", u.volume + " mL"], ["Unit / Bag", u.bag || "—"], ["Collection Date", u.collected],
     ["Expiration Date", u.expires + " (" + (u.days < 0 ? "expired" : u.days + " days remaining") + ")"]].forEach(function (x) {
      var d = node("div"); d.appendChild(node("dt", x[0])); d.appendChild(node("dd", x[1])); g.appendChild(d);
    });
    detail.appendChild(g);
    var f = node("form"); f.method = "post"; f.action = dir.dataset.url + u.id;
    var l1 = node("label", "Update Status"), sel = node("select"); sel.name = "status";
    ["Available", "Reserved", "Dispatched", "Expired"].forEach(function (s) { var o = node("option", s); o.selected = s === u.status; sel.appendChild(o); });
    var l2 = node("label", "Dispatch Destination / Remarks"), r = node("input"); r.name = "remarks"; r.value = u.remarks; r.maxLength = 200; r.placeholder = "e.g. Released to hospital or remarks";
    l1.appendChild(sel); l2.appendChild(r); f.appendChild(l1); f.appendChild(l2); f.appendChild(node("button", "Save Changes", "btn full"));
    detail.appendChild(f);
    if (dir.dataset.role === "admin") {
      var df = node("form", null, "ud-del"); df.method = "post"; df.action = dir.dataset.url + u.id + "/delete"; df.dataset.confirm = "Delete blood unit " + u.code + "? This cannot be undone.";
      df.appendChild(node("button", "Delete Unit", "btn danger full")); detail.appendChild(df);
    }
  }
  q.addEventListener("input", function () { page = 0; draw(); }); type.addEventListener("change", function () { page = 0; draw(); });
  document.getElementById("up").addEventListener("click", function () { page--; draw(); });
  document.getElementById("un").addEventListener("click", function () { page++; draw(); });
  if (all.length) { cur = all[0]; show(cur); }
  draw();
})();
