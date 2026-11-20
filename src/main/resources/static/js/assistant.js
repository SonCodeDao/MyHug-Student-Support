(() => {
  'use strict';
  const form = document.getElementById('assistant-form');
  if (!form || !window.ReadableStream) return;
  const feed = document.getElementById('assistant-feed');
  const input = document.getElementById('message');
  const conversation = document.getElementById('conversationId');
  const send = document.getElementById('assistant-send');
  const stop = document.getElementById('assistant-stop');
  const status = document.getElementById('assistant-status');
  const connection = document.getElementById('assistant-connection');
  const english = document.documentElement.lang === 'en';
  const t = (vi, en) => english ? en : vi;
  let busy = false, activeRequest;
  const scroll = () => { feed.scrollTop = feed.scrollHeight; };

  function inline(parent, value) {
    value.split(/(\*\*[^*]+\*\*)/g).forEach(part => {
      if (part.startsWith('**') && part.endsWith('**')) {
        const strong = document.createElement('strong'); strong.textContent = part.slice(2, -2); parent.append(strong);
      } else parent.append(document.createTextNode(part));
    });
  }
  function render(element, value) {
    element.replaceChildren();
    let list;
    for (const line of value.split('\n')) {
      const bullet = line.match(/^\s*(?:[-*]|\d+[.)])\s+(.+)/);
      if (bullet) {
        if (!list) { list = document.createElement('ul'); element.append(list); }
        const item = document.createElement('li'); inline(item, bullet[1]); list.append(item);
      } else {
        list = null;
        if (line.trim()) { const p = document.createElement('p'); inline(p, line); element.append(p); }
      }
    }
  }
  document.querySelectorAll('.message-content').forEach(element => render(element, element.textContent));
  function message(role, value) {
    const article = document.createElement('article'); article.className = 'assistant-message ' + role;
    const bubble = document.createElement('div'); bubble.className = 'assistant-bubble';
    const content = document.createElement('div'); content.className = 'message-content'; render(content, value);
    bubble.append(content); article.append(bubble); feed.append(article); scroll();
    return { article, bubble, content };
  }
  function setBusy(value) {
    busy = value; send.disabled = value; input.readOnly = value; stop.hidden = !value;
    form.setAttribute('aria-busy', String(value));
  }
  async function submit(question, retryId) {
    if (busy || !question.trim()) return;
    document.getElementById('assistant-welcome')?.remove();
    document.querySelector('.assistant-pending')?.remove();
    const user = retryId ? null : message('student', question);
    const answer = message('assistant', '');
    const waiting = document.createElement('div'); waiting.className = 'assistant-thinking';
    waiting.textContent = t('TimeLess đang đọc câu hỏi…', 'TimeLess is reading your question…'); answer.content.append(waiting);
    setBusy(true); input.value = ''; status.textContent = t('Đang kết nối Google…', 'Connecting to Google…');
    if (connection) { connection.className = 'small muted'; connection.textContent = t('Đang kết nối Gemini…', 'Connecting to Gemini…'); }
    let answerText = '', userMessageId = retryId, finished = false, failed = false, gotText = false;
    const startedAt = performance.now();
    const clock = setInterval(() => {
      if (!gotText) status.textContent = t('Đang chờ Google · ', 'Waiting for Google · ') + Math.floor((performance.now() - startedAt) / 1000) + 's';
    }, 1000);
    activeRequest = new AbortController();
    function errorBox(text, retryable) {
      failed = true; answer.article.classList.add('assistant-failed');
      if (connection) { connection.className = 'small connection-error'; connection.textContent = t('Chưa nhận được phản hồi · có thể thử lại', 'No response received · retry available'); }
      if (!answerText) answer.content.replaceChildren();
      const note = document.createElement('div'); note.className = 'assistant-error'; note.setAttribute('role','alert');
      const copy = document.createElement('p'); copy.textContent = text; note.append(copy);
      if (answerText) { const incomplete = document.createElement('small'); incomplete.textContent = t('Phần trả lời phía trên chưa hoàn tất.', 'The response above is incomplete.'); note.append(incomplete); }
      if (retryable) {
        const retry = document.createElement('button'); retry.type = 'button'; retry.className = 'button button-secondary'; retry.textContent = t('Thử lại', 'Retry');
        retry.addEventListener('click', () => { if (!busy) { answer.article.remove(); if (!userMessageId) user?.article.remove(); submit(question, userMessageId); } }); note.append(retry);
      }
      answer.bubble.append(note); scroll();
    }
    function event(name, data) {
      if (name === 'started') {
        conversation.value = data.conversationId; userMessageId = data.userMessageId;
        if (user) user.article.dataset.messageId = data.userMessageId;
        history.replaceState(null,'','/assistant?conversationId=' + data.conversationId);
        document.querySelectorAll('.assistant-history a').forEach(a => a.classList.remove('active'));
        let entry = document.querySelector('.assistant-history a[href="/assistant?conversationId=' + data.conversationId + '"]');
        if (!entry) { entry = document.createElement('a'); entry.href = '/assistant?conversationId=' + data.conversationId; entry.textContent = data.title; document.querySelector('.assistant-history').prepend(entry); }
        entry.classList.add('active');
        document.getElementById('assistant-escalate').href = '/student/cases/new?conversationId=' + data.conversationId;
      } else if (name === 'delta') {
        gotText = true; status.textContent = t('TimeLess đang trả lời…', 'TimeLess is replying…');
        answerText += data.text; render(answer.content, answerText); scroll();
      } else if (name === 'done') {
        finished = true; answerText = data.text; render(answer.content, answerText);
        if (connection) { connection.className = 'small ' + (data.provider === 'GEMINI' ? 'connection-ready' : 'muted'); connection.textContent = data.provider === 'GEMINI' ? t('Đã kết nối · Google Gemini', 'Connected · Google Gemini') : t('Hướng dẫn cục bộ · AI đang tắt', 'Local guidance · AI disabled'); }
        answer.article.dataset.messageId = data.messageId;
        const meta = document.createElement('div'); meta.className = 'assistant-message-meta';
        meta.textContent = (data.provider === 'GEMINI' ? 'Google Gemini' : t('Hướng dẫn cục bộ', 'Local guidance')) + ' · ' + ((performance.now() - startedAt)/1000).toFixed(1) + 's'; answer.bubble.append(meta);
        if (data.sources?.length) {
          const sources = document.createElement('div'); sources.className = 'assistant-sources';
          data.sources.forEach(source => { if (!source.url.startsWith('/student/guides?')) return; const a = document.createElement('a'); a.href = source.url; a.textContent = source.title; sources.append(a); }); answer.bubble.append(sources);
        }
        scroll();
      } else if (name === 'failure') errorBox(data.message, data.retryable);
    }
    try {
      const body = new URLSearchParams(new FormData(form)); body.set('message', question);
      if (retryId) body.set('retryMessageId', retryId);
      const response = await fetch('/assistant/message/stream', { method:'POST', body, signal:activeRequest.signal, headers:{Accept:'text/event-stream'} });
      if (!response.ok || !response.headers.get('content-type')?.includes('text/event-stream')) throw new Error('REQUEST');
      const reader = response.body.getReader(), decoder = new TextDecoder(); let buffer = '';
      while (true) {
        const chunk = await reader.read(); buffer += decoder.decode(chunk.value || new Uint8Array(), {stream:!chunk.done}).replace(/\r\n/g,'\n');
        let boundary;
        while ((boundary = buffer.indexOf('\n\n')) >= 0) {
          const frame = buffer.slice(0,boundary); buffer = buffer.slice(boundary + 2);
          let name = 'message'; const data = [];
          frame.split('\n').forEach(line => { if (line.startsWith('event:')) name = line.slice(6).trim(); if (line.startsWith('data:')) data.push(line.slice(5).trimStart()); });
          if (data.length) event(name, JSON.parse(data.join('\n')));
        }
        if (chunk.done) break;
      }
      if (!finished && !failed) throw new Error('INCOMPLETE');
    } catch (error) {
      if (!failed && !finished) errorBox(error.name === 'AbortError' ? t('Đã dừng trả lời. Bạn có thể thử lại.', 'Response stopped. You can retry.') : t('Kết nối bị gián đoạn hoặc phiên đã hết hạn. Thử lại; nếu vẫn lỗi hãy tải lại trang.', 'Connection interrupted or session expired. Retry, or reload the page if it continues.'), true);
    } finally {
      clearInterval(clock); status.textContent = ''; setBusy(false); activeRequest = null;
      if (failed && !userMessageId) input.value = question;
      input.focus({preventScroll:true});
    }
  }
  form.addEventListener('submit', event => { event.preventDefault(); if (form.reportValidity()) submit(input.value.trim(), null); });
  input.addEventListener('keydown', event => { if (event.key === 'Enter' && !event.shiftKey && !event.isComposing) { event.preventDefault(); if (!busy) form.requestSubmit(); } });
  stop.addEventListener('click', () => activeRequest?.abort());
  document.querySelectorAll('[data-prompt]').forEach(button => button.addEventListener('click', () => { input.value = button.dataset.prompt; input.focus(); }));
  document.getElementById('retry-pending')?.addEventListener('click', event => submit(event.currentTarget.dataset.message, event.currentTarget.dataset.messageId));
  if (window.ResizeObserver) new ResizeObserver(scroll).observe(feed);
  scroll();
})();
