// button ripple + live clock
document.addEventListener("click", e => {
  const b = e.target.closest(".btn"); if (!b) return;
  const r = document.createElement("span"), d = Math.max(b.clientWidth, b.clientHeight), k = b.getBoundingClientRect();
  r.className = "ripple";
  r.style.cssText = `width:${d}px;height:${d}px;left:${e.clientX - k.left - d / 2}px;top:${e.clientY - k.top - d / 2}px`;
  b.appendChild(r); setTimeout(() => r.remove(), 600);
});
const clock = document.getElementById("clock");
if (clock) setInterval(() => clock.textContent = new Date().toLocaleTimeString([], {hour: "2-digit", minute: "2-digit"}), 1000);
