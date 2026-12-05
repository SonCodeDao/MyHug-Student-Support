(() => {
  "use strict";
  const form = document.getElementById("assistant-form");
  if (!form || !window.ReadableStream) return;
  const feed = document.getElementById("assistant-feed");
  const input = document.getElementById("message");
  const conversation = document.getElementById("conversationId");
  const send = document.getElementById("assistant-send");
  const filePicker = document.getElementById("assistant-files");
  const fileList = document.getElementById("assistant-file-list");
  const stop = document.getElementById("assistant-stop");
  const status = document.getElementById("assistant-status");
  const connection = document.getElementById("assistant-connection");
  const english = document.documentElement.lang === "en";
  const t = (vi, en) => (english ? en : vi);
  const layout = document.querySelector(".assistant-layout");
  const historyToggle = document.getElementById("assistant-history-toggle");
  const historyClose = document.getElementById("assistant-history-close");
  const historyBackdrop = document.getElementById("assistant-history-backdrop");
  const narrow = window.matchMedia("(max-width:600px)");
  function setHistory(collapsed, remember = true) {
    layout.classList.toggle("history-collapsed", collapsed);
    historyToggle.setAttribute("aria-expanded", String(!collapsed));
    const label = collapsed
      ? t("Mở danh sách hội thoại", "Open conversations")
      : t("Thu gọn danh sách hội thoại", "Collapse conversations");
    historyToggle.setAttribute("aria-label", label);
    historyToggle.title = label;
    historyBackdrop.hidden = collapsed || !narrow.matches;
    if (
      collapsed &&
      document.getElementById("assistant-conversations").contains(document.activeElement)
    )
      historyToggle.focus();
    if (!collapsed && remember && narrow.matches)
      document
        .querySelector("#assistant-conversations a, #assistant-conversations button")
        ?.focus();
    if (remember) {
      try {
        localStorage.setItem("myhug.assistant.history-collapsed", String(collapsed));
      } catch {}
    }
  }
  let storedHistory;
  try {
    storedHistory = localStorage.getItem("myhug.assistant.history-collapsed");
  } catch {}
  setHistory(
    storedHistory === null || storedHistory === undefined ? true : storedHistory === "true",
    false,
  );
  historyToggle.addEventListener("click", () =>
    setHistory(!layout.classList.contains("history-collapsed")),
  );
  historyClose.addEventListener("click", () => setHistory(true));
  historyBackdrop.addEventListener("click", () => setHistory(true));
  layout.addEventListener("keydown", (e) => {
    if (e.key === "Escape") setHistory(true);
  });
  narrow.addEventListener("change", () =>
    setHistory(narrow.matches || layout.classList.contains("history-collapsed"), false),
  );
  const providerLabel = (p) =>
    ({
      GEMINI: t("Google Gemini", "Google Gemini"),
      GEMINI_ACADEMIC: t("Gemini · tra cứu học vụ", "Gemini · academic lookup"),
      ACADEMIC: t("Học vụ MyHug · chỉ đọc", "MyHug academics · read only"),
      POLICY: t("Phạm vi trợ lý MyHug", "MyHug assistant scope"),
      LOCAL: t("Hướng dẫn MyHug", "MyHug guidance"),
    })[p] || t("Hướng dẫn MyHug", "MyHug guidance");
  let busy = false,
    activeRequest;
  const scroll = () => {
    feed.scrollTop = feed.scrollHeight;
  };

  function allowedSource(url) {
    if (typeof url !== "string" || url.includes("\\") || /[\r\n]/.test(url)) return false;
    if (
      url === "/student" ||
      /^\/university(?:\/|\?|$)/.test(url) ||
      /^\/student\/(?:academics|guides|procedures|documents|applications|appointments|profile|enquiries|notifications)(?:\?[^\r\n]*)?$/.test(
        url,
      ) ||
      /^\/student\/applications\/[1-9][0-9]*(?:\/result(?:\.pdf)?)?$/.test(url) ||
      /^\/student\/cases\/[1-9][0-9]*$/.test(url)
    )
      return true;
    try {
      const u = new URL(url);
      return (
        u.protocol === "https:" &&
        !u.username &&
        !u.password &&
        !u.port &&
        [
          "www.eclipse.org",
          "adoptium.net",
          "code.visualstudio.com",
          "www.microsoft.com",
          "learn.microsoft.com",
          "git-scm.com",
          "nodejs.org",
          "www.libreoffice.org",
          "projectlombok.org",
          "spring.io",
          "dev.java",
          "developer.mozilla.org",
        ].includes(u.hostname)
      );
    } catch {
      return false;
    }
  }
  function inline(parent, value) {
    const parts = value.split(/(\*\*[^*]+\*\*|`[^`]+`|\*[^*\n]+\*|\[[^\]]+\]\([^)]+\))/g);
    parts.forEach((part) => {
      if (part.startsWith("**") && part.endsWith("**")) {
        const node = document.createElement("strong");
        node.textContent = part.slice(2, -2);
        parent.append(node);
      } else if (part.startsWith("`") && part.endsWith("`")) {
        const node = document.createElement("code");
        node.textContent = part.slice(1, -1);
        parent.append(node);
      } else if (part.startsWith("*") && part.endsWith("*")) {
        const node = document.createElement("em");
        node.textContent = part.slice(1, -1);
        parent.append(node);
      } else if (part.startsWith("[")) {
        const match = part.match(/^\[([^\]]+)\]\(([^)]+)\)$/);
        if (match && allowedSource(match[2])) {
          const link = document.createElement("a");
          link.href = match[2];
          link.textContent = match[1];
          if (match[2].startsWith("https://")) {
            link.target = "_blank";
            link.rel = "noopener noreferrer";
          }
          parent.append(link);
        } else parent.append(document.createTextNode(part));
      } else parent.append(document.createTextNode(part));
    });
  }
  function render(element, value) {
    element.replaceChildren();
    let list, listType, code, paragraph;
    for (const line of value.split("\n")) {
      if (line.trim().startsWith("```")) {
        list = null;
        paragraph = null;
        if (code) code = null;
        else {
          const pre = document.createElement("pre");
          code = document.createElement("code");
          pre.append(code);
          element.append(pre);
        }
        continue;
      }
      if (code) {
        code.append(document.createTextNode(line + "\n"));
        continue;
      }
      const heading = line.match(/^\s*(#{1,3})\s+(.+)/),
        bullet = line.match(/^\s*[-*]\s+(.+)/),
        ordered = line.match(/^\s*\d+[.)]\s+(.+)/),
        quote = line.match(/^\s*>\s?(.*)/);
      if (!line.trim()) {
        list = null;
        paragraph = null;
        continue;
      }
      if (heading) {
        list = null;
        paragraph = null;
        const h = document.createElement(heading[1].length === 1 ? "h2" : "h3");
        inline(h, heading[2]);
        element.append(h);
        continue;
      }
      if (bullet || ordered) {
        paragraph = null;
        const type = ordered ? "ol" : "ul";
        if (!list || listType !== type) {
          list = document.createElement(type);
          listType = type;
          element.append(list);
        }
        const item = document.createElement("li");
        inline(item, (bullet || ordered)[1]);
        list.append(item);
        continue;
      }
      list = null;
      if (quote) {
        paragraph = null;
        const block = document.createElement("blockquote");
        inline(block, quote[1]);
        element.append(block);
        continue;
      }
      if (!paragraph) {
        paragraph = document.createElement("p");
        element.append(paragraph);
      } else paragraph.append(document.createElement("br"));
      inline(paragraph, line);
    }
  }
  document
    .querySelectorAll(".assistant-message.assistant .message-content")
    .forEach((element) => render(element, element.textContent));
  function message(role, value) {
    const article = document.createElement("article");
    article.className = "assistant-message " + role;
    const bubble = document.createElement("div");
    bubble.className = "assistant-bubble";
    const content = document.createElement("div");
    content.className = "message-content";
    if (role === "assistant") render(content, value);
    else content.textContent = value;
    bubble.append(content);
    article.append(bubble);
    feed.append(article);
    scroll();
    return { article, bubble, content };
  }
  const fileSize = (bytes) =>
    bytes < 1024 * 1024
      ? Math.max(1, Math.round(bytes / 1024)) + " KB"
      : (bytes / 1024 / 1024).toFixed(1) + " MB";
  function showMessageFiles(article, files, saved) {
    if (!article || !files?.length) return;
    let list = article.querySelector(".assistant-attachment-list");
    if (!list) {
      list = document.createElement("div");
      list.className = "assistant-attachment-list";
      article.querySelector(".assistant-bubble").append(list);
    }
    list.replaceChildren();
    files.forEach((file) => {
      const label = file.fileName || file.name || "Tệp đính kèm";
      const item =
        saved && file.attachmentId ? document.createElement("a") : document.createElement("span");
      item.className = "assistant-attachment";
      if (saved && file.attachmentId)
        item.href = "/student/messages/attachments/" + encodeURIComponent(file.attachmentId);
      const icon = document.createElement("span");
      icon.setAttribute("aria-hidden", "true");
      icon.textContent = "↧";
      const name = document.createElement("span");
      name.textContent =
        label + (file.sizeBytes || file.size ? " · " + fileSize(file.sizeBytes || file.size) : "");
      item.append(icon, name);
      list.append(item);
    });
  }
  function setBusy(value) {
    busy = value;
    send.disabled = value;
    input.readOnly = value;
    stop.hidden = !value;
    filePicker.disabled = value;
    form.setAttribute("aria-busy", String(value));
  }
  async function submit(question, retryId) {
    const selectedFiles = retryId || !filePicker ? [] : Array.from(filePicker.files);
    if (busy || (!question.trim() && !selectedFiles.length)) return;
    document.getElementById("assistant-welcome")?.remove();
    document.querySelector(".assistant-pending")?.remove();
    const user = retryId ? null : message("student", question);
    if (user && selectedFiles.length) showMessageFiles(user.article, selectedFiles, false);
    const answer = message("assistant", "");
    const showAnswerStart = () => {
      feed.scrollTop +=
        answer.article.getBoundingClientRect().top - feed.getBoundingClientRect().top - 12;
    };
    const waiting = document.createElement("div");
    waiting.className = "assistant-thinking";
    waiting.textContent = t("MyHug đang đọc câu hỏi…", "MyHug is reading your question…");
    answer.content.append(waiting);
    setBusy(true);
    input.value = "";
    status.textContent = t("Đang xử lý câu hỏi…", "Processing your question…");
    if (connection) {
      connection.className = "small muted";
      connection.textContent = t("Đang kiểm tra phạm vi và nguồn…", "Checking scope and sources…");
    }
    let answerText = "",
      userMessageId = retryId,
      finished = false,
      failed = false,
      gotText = false;
    const startedAt = performance.now();
    const clock = setInterval(() => {
      if (!gotText)
        status.textContent =
          t("Đang xử lý · ", "Processing · ") +
          Math.floor((performance.now() - startedAt) / 1000) +
          "s";
    }, 1000);
    activeRequest = new AbortController();
    function errorBox(text, retryable) {
      failed = true;
      answer.article.classList.add("assistant-failed");
      if (connection) {
        connection.className = "small connection-error";
        connection.textContent = t(
          "Chưa nhận được phản hồi · có thể thử lại",
          "No response received · retry available",
        );
      }
      if (!answerText) answer.content.replaceChildren();
      const note = document.createElement("div");
      note.className = "assistant-error";
      note.setAttribute("role", "alert");
      const copy = document.createElement("p");
      copy.textContent = text;
      note.append(copy);
      if (answerText) {
        const incomplete = document.createElement("small");
        incomplete.textContent = t(
          "Phần trả lời phía trên chưa hoàn tất.",
          "The response above is incomplete.",
        );
        note.append(incomplete);
      }
      if (retryable) {
        const retry = document.createElement("button");
        retry.type = "button";
        retry.className = "button button-secondary";
        retry.textContent = t("Thử lại", "Retry");
        retry.addEventListener("click", () => {
          if (!busy) {
            answer.article.remove();
            if (!userMessageId) user?.article.remove();
            submit(question, userMessageId);
          }
        });
        note.append(retry);
      }
      answer.bubble.append(note);
      scroll();
    }
    function event(name, data) {
      if (name === "started") {
        conversation.value = data.conversationId;
        userMessageId = data.userMessageId;
        if (user) {
          user.article.dataset.messageId = data.userMessageId;
          if (data.safeMessage) user.content.textContent = data.safeMessage;
          showMessageFiles(user.article, data.attachments, true);
        }
        history.replaceState(null, "", "/assistant?conversationId=" + data.conversationId);
        document
          .querySelectorAll(".assistant-history a")
          .forEach((a) => a.classList.remove("active"));
        let entry = document.querySelector(
          '.assistant-history a[href="/assistant?conversationId=' + data.conversationId + '"]',
        );
        if (!entry) {
          entry = document.createElement("a");
          entry.href = "/assistant?conversationId=" + data.conversationId;
          entry.textContent = data.title;
          document.querySelector(".assistant-history").prepend(entry);
        }
        entry.classList.add("active");
        document.getElementById("assistant-escalate").href =
          "/student/cases/new?conversationId=" + data.conversationId;
      } else if (name === "delta") {
        gotText = true;
        status.textContent = t("MyHug đang trả lời…", "MyHug is replying…");
        answerText += data.text;
        render(answer.content, answerText);
        showAnswerStart();
      } else if (name === "done") {
        finished = true;
        answerText = data.text;
        render(answer.content, answerText);
        if (connection) {
          connection.className =
            "small " + (data.provider.startsWith("GEMINI") ? "connection-ready" : "muted");
          connection.textContent = providerLabel(data.provider);
        }
        answer.article.dataset.messageId = data.messageId;
        const meta = document.createElement("div");
        meta.className = "assistant-message-meta";
        meta.textContent =
          providerLabel(data.provider) +
          " · " +
          ((performance.now() - startedAt) / 1000).toFixed(1) +
          "s";
        answer.bubble.append(meta);
        if (data.sources?.length) {
          const sources = document.createElement("div");
          sources.className = "assistant-sources";
          data.sources.forEach((source) => {
            if (!allowedSource(source.url)) return;
            const a = document.createElement("a");
            a.href = source.url;
            a.textContent = source.title;
            if (source.title.startsWith("Tải")) a.classList.add("assistant-action");
            if (source.url.startsWith("https://")) {
              a.target = "_blank";
              a.rel = "noopener noreferrer";
            }
            sources.append(a);
          });
          answer.bubble.append(sources);
        }
        showAnswerStart();
      } else if (name === "failure") errorBox(data.message, data.retryable);
    }
    try {
      const body = new FormData(form);
      body.delete("attachments");
      body.set("message", question);
      selectedFiles.forEach((file) => body.append("attachments", file, file.name));
      if (retryId) body.set("retryMessageId", retryId);
      const response = await fetch("/assistant/message/stream", {
        method: "POST",
        body,
        signal: activeRequest.signal,
        headers: { Accept: "text/event-stream" },
      });
      if (!response.ok || !response.headers.get("content-type")?.includes("text/event-stream"))
        throw new Error("REQUEST");
      const reader = response.body.getReader(),
        decoder = new TextDecoder();
      let buffer = "";
      while (true) {
        const chunk = await reader.read();
        buffer += decoder
          .decode(chunk.value || new Uint8Array(), { stream: !chunk.done })
          .replace(/\r\n/g, "\n");
        let boundary;
        while ((boundary = buffer.indexOf("\n\n")) >= 0) {
          const frame = buffer.slice(0, boundary);
          buffer = buffer.slice(boundary + 2);
          let name = "message";
          const data = [];
          frame.split("\n").forEach((line) => {
            if (line.startsWith("event:")) name = line.slice(6).trim();
            if (line.startsWith("data:")) data.push(line.slice(5).trimStart());
          });
          if (data.length) event(name, JSON.parse(data.join("\n")));
        }
        if (chunk.done) break;
      }
      if (!finished && !failed) throw new Error("INCOMPLETE");
    } catch (error) {
      if (!failed && !finished)
        errorBox(
          error.name === "AbortError"
            ? t("Đã dừng trả lời. Bạn có thể thử lại.", "Response stopped. You can retry.")
            : t(
                "Kết nối bị gián đoạn hoặc phiên đã hết hạn. Thử lại; nếu vẫn lỗi hãy tải lại trang.",
                "Connection interrupted or session expired. Retry, or reload the page if it continues.",
              ),
          true,
        );
    } finally {
      clearInterval(clock);
      status.textContent = "";
      setBusy(false);
      activeRequest = null;
      if (failed && !userMessageId) input.value = question;
      if (finished && filePicker) {
        filePicker.value = "";
        updateFilePicker();
      }
      input.focus({ preventScroll: true });
    }
  }
  form.addEventListener("submit", (event) => {
    event.preventDefault();
    if (!input.value.trim() && !filePicker.files.length) {
      status.textContent = t(
        "Nhập câu hỏi hoặc chọn tệp đính kèm.",
        "Enter a question or choose an attachment.",
      );
      input.focus();
      return;
    }
    if (fileList.dataset.error) {
      fileList.setAttribute("role", "alert");
      return;
    }
    if (form.reportValidity()) submit(input.value.trim(), null);
  });
  function updateFilePicker() {
    if (!filePicker || !fileList) return;
    delete fileList.dataset.error;
    fileList.removeAttribute("role");
    fileList.replaceChildren();
    const files = Array.from(filePicker.files);
    files.forEach((file, index) => {
      const chip = document.createElement("span");
      chip.className = "assistant-file-chip";
      const name = document.createElement("span");
      name.textContent = file.name + " · " + fileSize(file.size);
      const remove = document.createElement("button");
      remove.type = "button";
      remove.textContent = "×";
      remove.setAttribute("aria-label", t("Gỡ ", "Remove ") + file.name);
      remove.addEventListener("click", () => {
        const transfer = new DataTransfer();
        files.filter((_, current) => current !== index).forEach((item) => transfer.items.add(item));
        filePicker.files = transfer.files;
        updateFilePicker();
      });
      chip.append(name, remove);
      fileList.append(chip);
    });
    const total = files.reduce((sum, file) => sum + file.size, 0);
    if (
      files.length > 5 ||
      files.some((file) => file.size > 4 * 1024 * 1024) ||
      total > 6 * 1024 * 1024
    )
      fileList.dataset.error = t(
        "Tối đa 5 tệp, 4 MB mỗi tệp và 6 MB tổng cộng.",
        "Up to 5 files, 4 MB each and 6 MB total.",
      );
    else if (files.some((file) => !/\.(pdf|png|jpe?g|txt|csv|docx|xlsx|pptx)$/i.test(file.name)))
      fileList.dataset.error = t(
        "Chỉ nhận PDF, Word DOCX, Excel XLSX/CSV, PowerPoint PPTX, PNG, JPG hoặc TXT.",
        "Only PDF, Word DOCX, Excel XLSX/CSV, PowerPoint PPTX, PNG, JPG or TXT files are supported.",
      );
    if (fileList.dataset.error) fileList.setAttribute("role", "alert");
  }
  filePicker?.addEventListener("change", updateFilePicker);
  input.addEventListener("keydown", (event) => {
    if (event.key === "Enter" && !event.shiftKey && !event.isComposing) {
      event.preventDefault();
      if (!busy) form.requestSubmit();
    }
  });
  stop.addEventListener("click", () => activeRequest?.abort());
  document.querySelectorAll("[data-prompt]").forEach((button) =>
    button.addEventListener("click", () => {
      input.value = button.dataset.prompt;
      input.focus();
    }),
  );
  document
    .getElementById("retry-pending")
    ?.addEventListener("click", (event) =>
      submit(event.currentTarget.dataset.message, event.currentTarget.dataset.messageId),
    );
  if (window.ResizeObserver) new ResizeObserver(scroll).observe(feed);
  scroll();
})();
