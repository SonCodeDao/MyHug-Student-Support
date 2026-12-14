(() => {
  "use strict";
  const english = document.documentElement.lang === "en";
  document.querySelectorAll("[data-confirm]").forEach((button) => {
    button.addEventListener("click", (event) => {
      const question = english ? "Confirm this action?" : button.dataset.confirm;
      if (!window.confirm(question)) event.preventDefault();
    });
  });
  const actions = document.querySelector("[data-processing-actions]");
  if (actions) {
    const editor = document.getElementById("processing-editor");
    const note = document.getElementById("processing-note");
    const label = document.getElementById("processing-label");
    const submit = document.getElementById("processing-submit");
    let selected;
    actions.querySelectorAll("[data-processing-action]").forEach((button) => {
      button.addEventListener("click", () => {
        if (selected && selected !== button) {
          selected.setAttribute("aria-expanded", "false");
          note.value = "";
        }
        selected = button;
        button.setAttribute("aria-expanded", "true");
        label.textContent = button.dataset.noteLabel;
        submit.value = button.dataset.processingAction;
        submit.textContent = button.dataset.submitLabel || button.textContent.trim();
        editor.hidden = false;
        note.disabled = false;
        submit.disabled = false;
        note.focus();
      });
    });
    submit.addEventListener("click", (event) => {
      if (submit.value === "APPROVAL_PENDING" && !window.confirm(
        english ? "Send the application for approval?" : "Gửi hồ sơ để trưởng phòng duyệt?"
      )) event.preventDefault();
    });
    document.getElementById("processing-cancel").addEventListener("click", () => {
      editor.hidden = true;
      note.value = "";
      note.disabled = true;
      submit.disabled = true;
      selected.setAttribute("aria-expanded", "false");
      selected.focus();
      selected = null;
    });
  }
  document.querySelectorAll("input[type=file]").forEach((input) => {
    input.addEventListener("change", () => {
      const file = input.files[0];
      const invalid =
        file && (file.size > 5 * 1024 * 1024 || !/\.(pdf|png|jpe?g)$/i.test(file.name));
      input.setCustomValidity(
        invalid
          ? english
            ? "Choose a PDF, PNG or JPG file up to 5 MB."
            : "Chọn tệp PDF, PNG hoặc JPG tối đa 5 MB."
          : "",
      );
      if (invalid) input.reportValidity();
    });
  });
  document.getElementById("print-result")?.addEventListener("click", () => window.print());
  const flash = document.querySelector(".notice-error");
  if (flash) {
    flash.setAttribute("tabindex", "-1");
    flash.focus({ preventScroll: true });
  }
})();
