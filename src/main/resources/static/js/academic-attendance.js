document.addEventListener("DOMContentLoaded", () => {
  const markAll = document.querySelector("[data-mark-all-present]");
  const setAttendance = (toggle, present) => {
    const row = toggle.closest("tr");
    const status = row?.querySelector("[data-attendance-status]");
    const label = toggle.querySelector("[data-attendance-label]");
    if (!status || !label) return;

    status.value = present ? "PRESENT" : "ABSENT";
    toggle.setAttribute("aria-checked", String(present));
    toggle.classList.toggle("is-present", present);
    label.textContent = present ? "Có mặt" : "Vắng";
  };

  document.querySelectorAll("[data-attendance-toggle]").forEach((toggle) => {
    toggle.addEventListener("click", () => {
      setAttendance(toggle, toggle.getAttribute("aria-checked") !== "true");
    });
  });

  markAll?.addEventListener("click", () => {
    document.querySelectorAll("[data-attendance-toggle]").forEach((toggle) => {
      setAttendance(toggle, true);
    });
  });
});
