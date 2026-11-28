(() => {
  const history = document.getElementById('support-chat-history');
  if (history) {
    const toLatest = () => { history.scrollTop = history.scrollHeight; };
    requestAnimationFrame(() => requestAnimationFrame(toLatest));
    window.addEventListener('pageshow', toLatest);
    if (window.ResizeObserver) new ResizeObserver(toLatest).observe(history);
    new MutationObserver(toLatest).observe(history, { childList: true, subtree: true });
  }

  const form = document.getElementById('support-chat-form');
  const picker = document.getElementById('support-chat-attachments');
  const list = document.getElementById('support-chat-files-selected');
  const body = document.getElementById('chat-message');
  if (!form || !picker || !list) return;

  const maxFiles = 5, maxEach = 4 * 1024 * 1024, maxTotal = 6 * 1024 * 1024;
  const size = bytes => bytes < 1024 * 1024 ? Math.max(1, Math.round(bytes / 1024)) + ' KB' : (bytes / 1024 / 1024).toFixed(1) + ' MB';
  function update() {
    delete list.dataset.error;
    list.removeAttribute('role');
    list.replaceChildren();
    const files = Array.from(picker.files);
    files.forEach((file, index) => {
      const chip = document.createElement('span'); chip.className = 'support-chat-file-chip';
      const name = document.createElement('span'); name.textContent = file.name + ' · ' + size(file.size);
      const remove = document.createElement('button'); remove.type = 'button'; remove.textContent = '×';
      remove.setAttribute('aria-label', 'Gỡ ' + file.name);
      remove.addEventListener('click', () => {
        const transfer = new DataTransfer();
        files.filter((_, current) => current !== index).forEach(item => transfer.items.add(item));
        picker.files = transfer.files; update();
      });
      chip.append(name, remove); list.append(chip);
    });
  }
  picker.addEventListener('change', update);
  form.addEventListener('submit', event => {
    const files = Array.from(picker.files);
    const total = files.reduce((sum, file) => sum + file.size, 0);
    if (!(body.value.trim() || files.length)) {
      event.preventDefault(); body.focus(); body.setCustomValidity('Nhập tin nhắn hoặc chọn tệp đính kèm.'); body.reportValidity(); body.setCustomValidity(''); return;
    }
    if (files.length > maxFiles || files.some(file => file.size > maxEach) || total > maxTotal) {
      event.preventDefault(); list.dataset.error = 'Tối đa 5 tệp, 4 MB mỗi tệp và 6 MB tổng cộng.'; list.setAttribute('role', 'alert'); return;
    }
    if (files.some(file => !/\.(pdf|png|jpe?g|txt|csv|docx|xlsx|pptx)$/i.test(file.name))) {
      event.preventDefault(); list.dataset.error = 'Chỉ nhận PDF, Word DOCX, Excel XLSX/CSV, PowerPoint PPTX, PNG, JPG hoặc TXT.'; list.setAttribute('role', 'alert');
    }
  });
})();
