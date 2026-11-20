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

  // Filter options stay visible; the original select remains the submitted field.
  document.querySelectorAll('.portal-filter select').forEach(select => {
    if (select.multiple || select.options.length > 12) return;
    const choices = document.createElement('div'); choices.className = 'filter-choice-group';
    choices.setAttribute('role','group');
    choices.setAttribute('aria-label', document.querySelector('label[for="' + select.id + '"]')?.textContent || (english ? 'Filter' : 'Bộ lọc'));
    [...select.options].forEach(option => {
      const button = document.createElement('button'); button.type = 'button';
      button.textContent = option.textContent; button.disabled = option.disabled;
      button.setAttribute('aria-pressed',String(option.selected));
      button.addEventListener('click', () => { select.value = option.value; select.form.requestSubmit(); });
      choices.append(button);
    });
    select.hidden = true; select.after(choices);
  });
})();
