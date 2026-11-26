(() => {
  'use strict';
  const english = document.documentElement.lang === 'en';
  const main = document.querySelector('main');
  if (main) { main.id = 'main-content'; main.tabIndex = -1; }
  const sidebar = document.getElementById('app-navigation');
  const toggle = document.getElementById('navigation-toggle');
  const backdrop = document.getElementById('navigation-backdrop');
  const mobile = matchMedia('(max-width:900px)');
  function closeNavigation() {
    document.body.classList.remove('navigation-open');
    toggle?.setAttribute('aria-expanded', 'false');
    if (backdrop) backdrop.hidden = true;
    if (sidebar) sidebar.inert = mobile.matches;
  }
  toggle?.addEventListener('click', () => {
    if (document.body.classList.contains('navigation-open')) closeNavigation();
    else {
      document.body.classList.add('navigation-open');
      toggle.setAttribute('aria-expanded', 'true');
      backdrop.hidden = false; sidebar.inert = false;
      sidebar.querySelector('a')?.focus();
    }
  });
  backdrop?.addEventListener('click', () => { closeNavigation(); toggle?.focus(); });
  mobile.addEventListener('change', closeNavigation);
  closeNavigation();
  document.addEventListener('keydown', event => {
    if (event.key === 'Escape') {
      if (document.body.classList.contains('navigation-open')) { closeNavigation(); toggle.focus(); }
      document.querySelectorAll('.account-menu[open]').forEach(menu => menu.open = false);
    }
    if (event.key === 'Tab' && document.body.classList.contains('navigation-open')) {
      const links = [...sidebar.querySelectorAll('a')];
      if (event.shiftKey && document.activeElement === links[0]) { event.preventDefault(); toggle.focus(); }
      else if (!event.shiftKey && document.activeElement === links.at(-1)) { event.preventDefault(); toggle.focus(); }
      else if (!event.shiftKey && document.activeElement === toggle) { event.preventDefault(); links[0]?.focus(); }
      else if (event.shiftKey && document.activeElement === toggle) { event.preventDefault(); links.at(-1)?.focus(); }
    }
  });
  document.addEventListener('click', event => {
    const menu = document.querySelector('.account-menu[open]');
    if (menu && !menu.contains(event.target)) menu.open = false;
  });
  const path = location.pathname, view = new URLSearchParams(location.search).get('view');
  const links = [...document.querySelectorAll('.app-sidebar nav>a, .public-nav>a')];
  const matches = links.filter(link => {
    const target = new URL(link.href);
    if (link.dataset.navPrefix?.split('|').some(prefix => path.startsWith(prefix))) return true;
    if (link.hasAttribute('data-nav-exact')) return path === target.pathname;
    if (link.dataset.navView) {
      const selectedView = view || (path.endsWith('/workspace') ? 'applications' : 'enquiries');
      return path === target.pathname && selectedView === link.dataset.navView;
    }
    return path === target.pathname || (target.pathname !== '/' && path.startsWith(target.pathname + '/'));
  }).sort((a,b) => new URL(b.href).pathname.length - new URL(a.href).pathname.length);
  matches[0]?.setAttribute('aria-current', 'page');

  // One keyboard-accessible select visual used throughout the portal. The
  // original field stays in the form so MVC binding and native validation work.
  document.querySelectorAll('select:not([multiple]):not([data-native-select])').forEach((select, index) => {
    const label = [...document.querySelectorAll('label[for]')].find(item => item.htmlFor === select.id);
    const wrapper = document.createElement('div'); wrapper.className = 'select-control';
    const trigger = document.createElement('button'); trigger.type = 'button'; trigger.className = 'select-trigger';
    trigger.setAttribute('role', 'combobox'); trigger.setAttribute('aria-haspopup', 'listbox'); trigger.setAttribute('aria-expanded', 'false');
    trigger.setAttribute('aria-label', label?.textContent?.trim() || select.getAttribute('aria-label') || (english ? 'Choose an option' : 'Chọn một tùy chọn'));
    const list = document.createElement('div'); list.className = 'select-menu'; list.setAttribute('role', 'listbox'); list.id = 'select-menu-' + (select.id || index);
    trigger.setAttribute('aria-controls', list.id);
    const options = [...select.options];
    options.forEach((option, optionIndex) => {
      const item = document.createElement('button'); item.type = 'button'; item.className = 'select-option'; item.setAttribute('role', 'option');
      item.textContent = option.textContent.trim(); item.disabled = option.disabled; item.dataset.value = option.value;
      if (option.parentElement.tagName === 'OPTGROUP') item.dataset.group = option.parentElement.label;
      item.addEventListener('click', () => choose(option.value, true)); list.append(item);
    });
    const source = document.createElement('span'); source.className = 'select-source-wrap';
    const parent = select.parentNode; parent.insertBefore(wrapper, select); wrapper.append(trigger, list, source); source.append(select);
    select.classList.add('select-source'); select.tabIndex = -1; select.setAttribute('aria-hidden', 'true');
    function sync() {
      const selected = select.selectedOptions[0]; trigger.textContent = selected?.textContent?.trim() || (english ? 'Choose…' : 'Chọn…');
      list.querySelectorAll('[role=option]').forEach(item => { const active = item.dataset.value === select.value; item.setAttribute('aria-selected', String(active)); item.classList.toggle('selected', active); });
      trigger.setAttribute('aria-invalid', String(select.getAttribute('aria-invalid') === 'true'));
    }
    function close(returnFocus = false) { wrapper.classList.remove('open'); trigger.setAttribute('aria-expanded', 'false'); if (returnFocus) trigger.focus(); }
    function open() { wrapper.classList.add('open'); trigger.setAttribute('aria-expanded', 'true'); (list.querySelector('[aria-selected=true]:not(:disabled)') || list.querySelector('.select-option:not(:disabled)'))?.focus(); }
    function choose(value, closeMenu) {
      select.value = value; select.dispatchEvent(new Event('change', {bubbles:true})); sync();
      if (closeMenu) close(true);
      const form = select.closest('form');
      if (select.closest('.portal-filter') && form && !form.querySelector('button[type=submit],input[type=submit]')) form.requestSubmit();
    }
    trigger.addEventListener('click', () => wrapper.classList.contains('open') ? close() : open());
    trigger.addEventListener('keydown', event => {
      if (['ArrowDown','ArrowUp','Enter',' '].includes(event.key)) { event.preventDefault(); if (!wrapper.classList.contains('open')) open(); }
    });
    list.addEventListener('keydown', event => {
      const enabled = [...list.querySelectorAll('.select-option:not(:disabled)')], current = enabled.indexOf(document.activeElement);
      let next = current;
      if (event.key === 'ArrowDown') next = Math.min(enabled.length - 1, current + 1);
      else if (event.key === 'ArrowUp') next = Math.max(0, current - 1);
      else if (event.key === 'Home') next = 0;
      else if (event.key === 'End') next = enabled.length - 1;
      else if (event.key === 'Enter' || event.key === ' ') { event.preventDefault(); document.activeElement.click(); return; }
      else if (event.key === 'Escape') { event.preventDefault(); close(true); return; }
      else if (event.key === 'Tab') { close(); return; }
      else return;
      event.preventDefault(); enabled[next]?.focus();
    });
    select.addEventListener('change', sync); select.addEventListener('invalid', event => { event.preventDefault(); trigger.setAttribute('aria-invalid','true'); trigger.focus(); });
    select.form?.addEventListener('reset', () => setTimeout(sync));
    document.addEventListener('click', event => { if (!wrapper.contains(event.target)) close(); });
    sync();
  });

  const themeButtons = [...document.querySelectorAll('[data-theme-toggle]')];
  function applyTheme(theme, persist = false) {
    const dark = theme === 'dark'; document.documentElement.dataset.theme = dark ? 'dark' : 'light';
    document.querySelector('meta[name="theme-color"]')?.setAttribute('content', dark ? '#111821' : '#f7f8fa');
    themeButtons.forEach(button => { button.setAttribute('aria-pressed', String(dark)); button.setAttribute('aria-label', dark ? (english ? 'Switch to light appearance' : 'Chuyển sang giao diện sáng') : (english ? 'Switch to dark appearance' : 'Chuyển sang giao diện tối')); });
    if (persist) try { localStorage.setItem('myhug.theme', dark ? 'dark' : 'light'); } catch {}
  }
  const savedTheme = (() => { try { return localStorage.getItem('myhug.theme'); } catch { return null; } })();
  applyTheme(savedTheme || (matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light'));
  themeButtons.forEach(button => button.addEventListener('click', () => applyTheme(document.documentElement.dataset.theme === 'dark' ? 'light' : 'dark', true)));
  window.addEventListener('storage', event => { if (event.key === 'myhug.theme') applyTheme(event.newValue || (matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light')); });
})();
