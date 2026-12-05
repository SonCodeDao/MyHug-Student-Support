(() => {
  const history = document.getElementById("support-chat-history");
  if (history) {
    const toLatest = () => {
      history.scrollTop = history.scrollHeight;
    };
    requestAnimationFrame(() => requestAnimationFrame(toLatest));
    window.addEventListener("pageshow", toLatest);
    if (window.ResizeObserver) new ResizeObserver(toLatest).observe(history);
    new MutationObserver(toLatest).observe(history, { childList: true, subtree: true });

    const live = document.getElementById("support-chat-live");
    const studentView = history.dataset.studentView === "true";
    let lastMessageId = Math.max(
      0,
      ...Array.from(
        history.querySelectorAll("[data-message-id]"),
        (item) => Number(item.dataset.messageId) || 0,
      ),
    );
    let polling = false,
      timer;
    const label = (state, vi, en) => {
      if (live) {
        live.dataset.state = state;
        live.textContent = document.documentElement.lang === "en" ? en : vi;
      }
    };
    const appendMessage = (item) => {
      if (!Number.isSafeInteger(Number(item.messageId)) || Number(item.messageId) <= lastMessageId)
        return;
      const role = ["STUDENT", "STAFF", "SYSTEM"].includes(item.senderRole)
        ? item.senderRole
        : "SYSTEM";
      const mine = (studentView && role === "STUDENT") || (!studentView && role === "STAFF");
      const article = document.createElement("article");
      article.className =
        "support-chat-message chat-" +
        role.toLowerCase() +
        (role === "SYSTEM" ? "" : mine ? " chat-mine" : " chat-theirs");
      article.dataset.messageId = String(item.messageId);
      const sender = document.createElement("small");
      sender.textContent =
        item.senderName || (role === "SYSTEM" ? "Cập nhật hệ thống" : "Người tham gia");
      article.append(sender);
      if (item.body) {
        const text = document.createElement("p");
        text.textContent = item.body;
        article.append(text);
      }
      if (Array.isArray(item.attachments) && item.attachments.length) {
        const files = document.createElement("div");
        files.className = "support-chat-files";
        item.attachments.forEach((file) => {
          if (!Number.isSafeInteger(Number(file.attachmentId))) return;
          const link = document.createElement("a");
          link.className = "support-chat-file";
          link.href = history.dataset.attachmentBase + encodeURIComponent(file.attachmentId);
          const icon = document.createElement("span");
          icon.setAttribute("aria-hidden", "true");
          icon.textContent = "↧";
          const name = document.createElement("span");
          name.textContent = file.fileName || "Tệp đính kèm";
          link.append(icon, name);
          files.append(link);
        });
        if (files.childElementCount) article.append(files);
      }
      const time = document.createElement("time");
      time.textContent = item.createdAt || "";
      article.append(time);
      history.querySelector(".support-chat-empty")?.remove();
      history.append(article);
      lastMessageId = Number(item.messageId);
    };
    const poll = async () => {
      if (polling || document.hidden || !history.dataset.updatesUrl) return;
      polling = true;
      try {
        const url =
          history.dataset.updatesUrl + "?afterMessageId=" + encodeURIComponent(lastMessageId);
        const response = await fetch(url, {
          credentials: "same-origin",
          cache: "no-store",
          headers: { Accept: "application/json" },
        });
        if ([401, 403, 404].includes(response.status)) {
          label("offline", "Mất kết nối", "Disconnected");
          clearInterval(timer);
          return;
        }
        if (!response.ok) throw new Error("Chat update unavailable");
        const updates = await response.json();
        (updates.messages || []).forEach(appendMessage);
        (updates.seenMessages || []).forEach((receipt) => {
          const id = String(receipt.messageId || "");
          const target = Array.from(history.querySelectorAll("[data-receipt]")).find(
            (item) => item.dataset.receipt === id,
          );
          if (target) {
            target.textContent =
              document.documentElement.lang === "en"
                ? "Seen · " + (receipt.readAt || "") + " ✓✓"
                : "Đã xem · " + (receipt.readAt || "") + " ✓✓";
            target.dataset.seen = "true";
          }
        });
        label("online", "Đang đồng bộ", "Live updates on");
      } catch {
        label("retrying", "Đang kết nối lại…", "Reconnecting…");
      } finally {
        polling = false;
      }
    };
    if (history.dataset.updatesUrl) {
      poll();
      timer = setInterval(poll, 2000);
      document.addEventListener("visibilitychange", () => {
        if (!document.hidden) poll();
      });
      window.addEventListener("online", poll);
    }
  }

  const form = document.getElementById("support-chat-form");
  const picker = document.getElementById("support-chat-attachments");
  const list = document.getElementById("support-chat-files-selected");
  const body = document.getElementById("chat-message");
  if (!form || !picker || !list) return;

  body?.addEventListener("keydown", (event) => {
    if (event.key === "Enter" && !event.shiftKey && !event.isComposing) {
      event.preventDefault();
      form.requestSubmit();
    }
  });

  const maxFiles = 5,
    maxEach = 4 * 1024 * 1024,
    maxTotal = 6 * 1024 * 1024;
  const size = (bytes) =>
    bytes < 1024 * 1024
      ? Math.max(1, Math.round(bytes / 1024)) + " KB"
      : (bytes / 1024 / 1024).toFixed(1) + " MB";
  function update() {
    delete list.dataset.error;
    list.removeAttribute("role");
    list.replaceChildren();
    const files = Array.from(picker.files);
    files.forEach((file, index) => {
      const chip = document.createElement("span");
      chip.className = "support-chat-file-chip";
      const name = document.createElement("span");
      name.textContent = file.name + " · " + size(file.size);
      const remove = document.createElement("button");
      remove.type = "button";
      remove.textContent = "×";
      remove.setAttribute("aria-label", "Gỡ " + file.name);
      remove.addEventListener("click", () => {
        const transfer = new DataTransfer();
        files.filter((_, current) => current !== index).forEach((item) => transfer.items.add(item));
        picker.files = transfer.files;
        update();
      });
      chip.append(name, remove);
      list.append(chip);
    });
  }
  picker.addEventListener("change", update);
  form.addEventListener("submit", (event) => {
    const files = Array.from(picker.files);
    const total = files.reduce((sum, file) => sum + file.size, 0);
    if (!(body.value.trim() || files.length)) {
      event.preventDefault();
      body.focus();
      body.setCustomValidity("Nhập tin nhắn hoặc chọn tệp đính kèm.");
      body.reportValidity();
      body.setCustomValidity("");
      return;
    }
    if (files.length > maxFiles || files.some((file) => file.size > maxEach) || total > maxTotal) {
      event.preventDefault();
      list.dataset.error = "Tối đa 5 tệp, 4 MB mỗi tệp và 6 MB tổng cộng.";
      list.setAttribute("role", "alert");
      return;
    }
    if (files.some((file) => !/\.(pdf|png|jpe?g|txt|csv|docx|xlsx|pptx)$/i.test(file.name))) {
      event.preventDefault();
      list.dataset.error =
        "Chỉ nhận PDF, Word DOCX, Excel XLSX/CSV, PowerPoint PPTX, PNG, JPG hoặc TXT.";
      list.setAttribute("role", "alert");
    }
  });
})();
