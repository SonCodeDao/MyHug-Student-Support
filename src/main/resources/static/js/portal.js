(() => {
  "use strict";
  const english = document.documentElement.lang === "en";
  document.querySelectorAll("[data-confirm]").forEach((button) => {
    button.addEventListener("click", (event) => {
      const question = english ? "Confirm this action?" : button.dataset.confirm;
      if (!window.confirm(question)) event.preventDefault();
    });
  });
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
