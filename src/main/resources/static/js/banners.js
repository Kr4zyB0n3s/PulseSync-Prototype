(function () {
  var root = document.getElementById("bn"), f = document.getElementById("bnForm"); if (!root || !f) return;
  var head = document.getElementById("bnHead"), save = document.getElementById("bnSave"), cancel = document.getElementById("bnCancel");
  var title = f.elements.title, sub = f.elements.subtitle, icon = f.elements.icon, img = f.elements.imageUrl, act = f.elements.active;

  function reset() {
    f.action = root.dataset.addurl; head.textContent = "Add a banner"; save.textContent = "Add banner"; cancel.hidden = true; f.classList.add("hidden");
    f.reset(); icon.dispatchEvent(new Event("change", { bubbles: true }));
  }
  root.addEventListener("click", function (e) {
    var b = e.target.closest("[data-edit]"); if (!b) return;
    var row = b.closest(".bn-row"), d = row.dataset;
    f.action = root.dataset.editurl + d.id + "/edit"; head.textContent = "Edit banner"; save.textContent = "Save changes"; cancel.hidden = false; f.classList.remove("hidden");
    title.value = d.title || ""; sub.value = d.subtitle || ""; img.value = d.image || "";
    icon.value = d.icon || "heart"; icon.dispatchEvent(new Event("change", { bubbles: true }));
    [].forEach.call(f.querySelectorAll("input[name=theme]"), function (r) { r.checked = r.value === d.theme; });
    act.checked = d.active === "true";
    f.scrollIntoView({ behavior: "smooth", block: "center" }); title.focus();
  });
  cancel.addEventListener("click", reset);
})();
