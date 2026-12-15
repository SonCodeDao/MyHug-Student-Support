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
      const imageOnly = !input.accept.includes(".pdf") && input.accept.includes(".png");
      const allowedExtension = imageOnly ? /\.(png|jpe?g)$/i : /\.(pdf|png|jpe?g)$/i;
      const invalid = file && (file.size > 5 * 1024 * 1024 || !allowedExtension.test(file.name));
      input.setCustomValidity(
        invalid
          ? (english ? "Choose " : "Chọn ")
            + (imageOnly ? (english ? "a PNG or JPG image" : "ảnh PNG hoặc JPG")
              : (english ? "a PDF, PNG or JPG file" : "tệp PDF, PNG hoặc JPG"))
            + (english ? " up to 5 MB." : " tối đa 5 MB.")
          : "",
      );
      if (invalid && !input.form?.hasAttribute("data-inline-validation")) input.reportValidity();
    });
  });
  document.querySelectorAll("form[data-inline-validation]").forEach((form) => {
    form.noValidate = true;
    const fields = Array.from(form.elements).filter((field) => field.willValidate);
    fields.forEach((field) => {
      const container = field.closest(".field");
      if (!container) return;
      const clear = () => {
        field.removeAttribute("aria-invalid");
        container.querySelector(".field-error")?.remove();
      };
      field.addEventListener("input", clear);
      field.addEventListener("change", clear);
    });
    form.addEventListener("submit", (event) => {
      const savingDraft = event.submitter?.value === "save";
      let firstInvalid;
      fields.forEach((field) => {
        if (field.validity.valid || (savingDraft && field.validity.valueMissing)) return;
        const container = field.closest(".field") || field.parentElement;
        let error = container.querySelector(".field-error");
        if (!error) {
          error = document.createElement("span");
          error.className = "field-error";
          error.setAttribute("role", "alert");
          container.append(error);
        }
        error.textContent = field.validity.customError
          ? field.validationMessage
          : field.validity.valueMissing
            ? field.type === "file"
              ? (english ? "Attach a portrait photo." : "Bạn cần đính kèm ảnh chân dung.")
              : (english ? "Complete this field." : "Vui lòng điền hoặc chọn mục này.")
            : field.validity.tooShort
              ? (english ? "Enter at least " : "Nhập ít nhất ") + field.minLength
                + (english ? " characters." : " ký tự.")
              : (english ? "Check the value in this field." : "Vui lòng kiểm tra giá trị đã nhập.");
        field.setAttribute("aria-invalid", "true");
        firstInvalid ??= field;
      });
      if (firstInvalid) {
        event.preventDefault();
        firstInvalid.focus();
      }
    });
    fields.find((field) => field.getAttribute("aria-invalid") === "true")?.focus();
  });
  document.querySelectorAll("[data-recipient-form]").forEach((form) => {
    const recipient = form.querySelector("select");
    const note = form.querySelector("[data-referral-note]");
    if (!recipient || !note) return;
    const textarea = note.querySelector("textarea");
    const update = () => {
      const needsNote = recipient.selectedOptions[0]?.hasAttribute("data-reviewer") ?? false;
      note.hidden = !needsNote;
      textarea.disabled = !needsNote;
      textarea.required = needsNote;
    };
    recipient.addEventListener("change", update);
    update();
  });
  document.getElementById("print-result")?.addEventListener("click", () => window.print());
})();
