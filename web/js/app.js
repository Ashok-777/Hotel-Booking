/* App shell, router, first-run setup and sign-in. */
(function () {
  'use strict';
  var esc = App.esc;
  var root = document.getElementById('app');

  var LOGO = '<svg viewBox="0 0 24 24"><path d="M4 19V8m0 7h16v4M20 15v-3a3 3 0 0 0-3-3H9v6"/><circle cx="7" cy="11.5" r="1.4"/></svg>';
  var I_MOON = '<svg viewBox="0 0 24 24"><path d="M20 14.5A8 8 0 0 1 9.5 4 8 8 0 1 0 20 14.5z"/></svg>';
  var I_SUN = '<svg viewBox="0 0 24 24"><circle cx="12" cy="12" r="4"/><path d="M12 2.5v2.2M12 19.3v2.2M2.5 12h2.2M19.3 12h2.2M5.3 5.3l1.6 1.6M17.1 17.1l1.6 1.6M5.3 18.7l1.6-1.6M17.1 6.9l1.6-1.6"/></svg>';
  var I_SOUND = '<svg viewBox="0 0 24 24"><path d="M4 9.5v5h3.5L12 18V6L7.5 9.5z"/><path class="wave" d="M15.5 9a4 4 0 0 1 0 6M18 6.5a7.5 7.5 0 0 1 0 11"/></svg>';
  var I_BELL = '<svg viewBox="0 0 24 24"><path d="M6 16.5V11a6 6 0 1 1 12 0v5.5l1.5 1.5h-15zM10 20.5a2 2 0 0 0 4 0"/></svg>';

  var GUEST_NAV = [['search', 'Find a room'], ['trips', 'My trips']];
  var STAFF_NAV = [['dashboard', 'Dashboard'], ['calendar', 'Calendar'], ['bookings', 'Bookings'], ['new', 'New booking'], ['rooms', 'Rooms'], ['guests', 'Guests'], ['waitlist', 'Waitlist']];

  function route() { return (location.hash.replace(/^#\/?/, '') || '').split('?')[0]; }
  function defaultRoute() { return App.isStaff() ? 'dashboard' : 'search'; }
  function allowed(r) {
    var staff = App.isStaff();
    var names = (staff ? STAFF_NAV : GUEST_NAV).map(function (x) { return x[0]; });
    if (App.isAdmin()) { names.push('settings'); }
    return names.indexOf(r) >= 0;
  }

  /* ------------------------------------------------------------ shell */
  App.renderShell = function () {
    var nav = (App.isStaff() ? STAFF_NAV.slice() : GUEST_NAV.slice());
    if (App.isAdmin()) { nav.push(['settings', 'Settings']); }
    var r = route();
    root.innerHTML =
      '<header class="topbar"><a class="brand" href="#/' + defaultRoute() + '"><span class="brand-mark">' + LOGO + '</span><span>' + esc(App.hotelName) + '</span></a>' +
      '<nav class="nav" aria-label="Main">' + nav.map(function (n) { return '<a href="#/' + n[0] + '"' + (n[0] === r ? ' aria-current="page"' : '') + '>' + n[1] + '</a>'; }).join('') + '</nav>' +
      '<div class="tools"><button class="icon-btn" data-sound-toggle aria-label="Toggle sounds">' + I_SOUND + '</button>' +
      '<button class="icon-btn" data-theme-toggle aria-label="Toggle dark mode">' + (App.theme() === 'dark' ? I_SUN : I_MOON) + '</button>' +
      '<div class="notif-wrap"><button class="icon-btn" id="bell" aria-label="Notifications" aria-expanded="false">' + I_BELL + '<span class="badge-dot" data-bell-count hidden>0</span></button>' +
      '<div class="notif-panel" id="notif-panel" hidden><header><strong>Notifications</strong></header><div id="notif-list"></div></div></div>' +
      '<div class="user-chip" title="' + esc(App.user.email) + '"><span class="name">' + esc(App.user.name) + '</span><span class="role-tag">' + esc(App.user.role.toLowerCase()) + '</span>' +
      '<button class="btn btn-sm btn-ghost" id="logout">Sign out</button></div></div></header>' +
      '<main id="view" tabindex="-1"></main>';
    App.setTheme(App.theme());
    App.syncSoundButton();
    App.syncBell();
    App.renderNotifPanel();
    bindShell();
    renderView();
  };

  function bindShell() {
    App.$('[data-theme-toggle]').addEventListener('click', function () {
      App.toggleTheme();
      App.$('[data-theme-toggle]').innerHTML = App.theme() === 'dark' ? I_SUN : I_MOON;
    });
    App.$('[data-sound-toggle]').addEventListener('click', function () { App.sound.toggle(); });
    var bell = App.$('#bell'), panel = App.$('#notif-panel');
    bell.addEventListener('click', function (e) {
      e.stopPropagation();
      var open = panel.hidden;
      panel.hidden = !open;
      bell.setAttribute('aria-expanded', String(open));
      if (open) { App.pollNotifications(); setTimeout(App.markNotificationsRead, 1200); }
    });
    panel.addEventListener('click', function (e) {
      e.stopPropagation();
      if (e.target.closest('[data-act="enable-system-notif"]')) { App.requestSystemNotifications(); }
    });
    document.addEventListener('click', function () { if (panel && !panel.hidden) { panel.hidden = true; bell.setAttribute('aria-expanded', 'false'); } });
    App.$('#logout').addEventListener('click', function () {
      App.setUser(null); location.hash = ''; App.toast('Signed out.', 'info', { silent: true }); App.boot(false);
    });
  }

  function renderView() {
    var r = route();
    if (!allowed(r)) { location.replace('#/' + defaultRoute()); return; }
    var view = document.getElementById('view');
    if (!view) { return; }
    var fresh = view.cloneNode(false);
    view.parentNode.replaceChild(fresh, view);   // drops listeners bound by the previous view
    fresh.id = 'view';
    App.$$('.nav a').forEach(function (a) { if (a.getAttribute('href') === '#/' + r) { a.setAttribute('aria-current', 'page'); } else { a.removeAttribute('aria-current'); } });
    try {
      if (r === 'new') { App.views.search(fresh, { staff: true }); }
      else if (r === 'search') { App.views.search(fresh, { staff: false }); }
      else { App.views[r](fresh); }
    } catch (e) {
      fresh.innerHTML = '<div class="card"><div class="form-error">' + esc(e.message) + '</div></div>';
    }
    if (App.lastNavigated !== r) { window.scrollTo(0, 0); App.lastNavigated = r; }
  }

  App.refresh = function () {
    var y = window.scrollY;
    renderView();
    window.scrollTo(0, y);
    App.pollNotifications();
  };
  App.onExternalChange = function () { if (App.user) { App.refresh(); } };
  window.addEventListener('hashchange', function () { if (App.user) { App.closeModals(); renderView(); } });

  /* ------------------------------------------------------------ setup + sign-in */
  function authShell(inner) {
    root.innerHTML = '<div class="topbar"><span class="brand"><span class="brand-mark">' + LOGO + '</span><span>' + esc(App.hotelName) + '</span></span><div class="tools"><button class="icon-btn" data-sound-toggle aria-label="Toggle sounds">' + I_SOUND + '</button><button class="icon-btn" data-theme-toggle aria-label="Toggle dark mode">' + (App.theme() === 'dark' ? I_SUN : I_MOON) + '</button></div></div>' +
      '<div class="auth-wrap" id="view">' + inner + '</div>';
    App.setTheme(App.theme());
    App.syncSoundButton();
    App.$('[data-theme-toggle]').addEventListener('click', function () { App.toggleTheme(); App.$('[data-theme-toggle]').innerHTML = App.theme() === 'dark' ? I_SUN : I_MOON; });
    App.$('[data-sound-toggle]').addEventListener('click', function () { App.sound.toggle(); });
  }

  function showError(form, msg) {
    var el = App.$('.form-error', form);
    el.textContent = msg; el.hidden = false;
    App.sound.play('error');
  }

  function renderSetup() {
    authShell('<div class="card auth-card"><div class="auth-hero"><div class="brand-mark">' + LOGO + '</div><h1>Set up your hotel</h1><p>Create the admin account and name the hotel. Everything is saved in this browser, so you start with a clean slate.</p></div>' +
      '<form id="setup" novalidate><div class="form-error" hidden></div>' +
      '<div class="field"><label for="su-h">Hotel name</label><input id="su-h" maxlength="60" autocomplete="organization" required></div>' +
      '<div class="field"><label for="su-n">Your name</label><input id="su-n" maxlength="60" autocomplete="name" required></div>' +
      '<div class="field"><label for="su-e">Admin email</label><input id="su-e" type="email" autocomplete="email" required></div>' +
      '<div class="field"><label for="su-p">Password</label><input id="su-p" type="password" autocomplete="new-password" required><span class="hint">At least 6 characters.</span></div>' +
      '<div class="row"><div class="field"><label for="su-c">Currency symbol</label><input id="su-c" maxlength="4" value="\u20B9"></div><div class="field"><label for="su-t">Tax (%)</label><input id="su-t" type="number" min="0" max="50" value="12"></div></div>' +
      '<button class="btn btn-primary btn-block" type="submit">Create hotel</button></form></div>');
    var form = App.$('#setup');
    form.addEventListener('submit', function (e) {
      e.preventDefault();
      try {
        var res = App.api('setup', { hotelName: val('su-h'), name: val('su-n'), email: val('su-e'), password: val('su-p'), currency: val('su-c'), taxPercent: val('su-t') });
        App.hotelName = val('su-h'); App.currency = val('su-c') || '\u20B9';
        App.setUser(res.user);
        App.toast('Your hotel is ready. Add a room type and some rooms to get started.', 'success');
        location.hash = '#/rooms';
        App.renderShell();
      } catch (ex) { showError(form, ex.message); }
    });
    function val(id) { return App.$('#' + id).value; }
  }

  function renderAuth(tab) {
    tab = tab || 'login';
    authShell('<div class="card auth-card"><div class="auth-hero"><div class="brand-mark">' + LOGO + '</div><h1>' + esc(App.hotelName) + '</h1><p>Sign in to book a room, or create a guest account. Staff sign in with the account the admin gave them.</p></div>' +
      '<div class="tabs" role="tablist" style="width:100%;margin-bottom:1.2rem"><button role="tab" style="flex:1" data-tab="login" aria-selected="' + (tab === 'login') + '">Sign in</button><button role="tab" style="flex:1" data-tab="register" aria-selected="' + (tab === 'register') + '">Create account</button></div>' +
      (tab === 'login'
        ? '<form id="login" novalidate><div class="form-error" hidden></div><div class="field"><label for="li-e">Email</label><input id="li-e" type="email" autocomplete="username" required></div><div class="field"><label for="li-p">Password</label><input id="li-p" type="password" autocomplete="current-password" required></div><button class="btn btn-primary btn-block" type="submit">Sign in</button></form>'
        : '<form id="register" novalidate><div class="form-error" hidden></div><div class="field"><label for="rg-n">Full name</label><input id="rg-n" maxlength="60" autocomplete="name" required></div><div class="field"><label for="rg-e">Email</label><input id="rg-e" type="email" autocomplete="email" required></div><div class="field"><label for="rg-ph">Phone (optional)</label><input id="rg-ph" type="tel" autocomplete="tel"></div><div class="field"><label for="rg-p">Password</label><input id="rg-p" type="password" autocomplete="new-password" required><span class="hint">At least 6 characters.</span></div><button class="btn btn-primary btn-block" type="submit">Create account</button></form>') + '</div>');
    App.$$('[data-tab]').forEach(function (b) { b.addEventListener('click', function () { renderAuth(b.dataset.tab); }); });
    function val(id) { return App.$('#' + id).value; }
    var login = App.$('#login'), reg = App.$('#register');
    if (login) {
      login.addEventListener('submit', function (e) {
        e.preventDefault();
        try { var res = App.api('login', { email: val('li-e'), password: val('li-p') }); enter(res.user, 'Welcome back, ' + res.user.name + '.'); } catch (ex) { showError(login, ex.message); }
      });
    }
    if (reg) {
      reg.addEventListener('submit', function (e) {
        e.preventDefault();
        try { var res = App.api('register', { name: val('rg-n'), email: val('rg-e'), phone: val('rg-ph'), password: val('rg-p') }); enter(res.user, 'Account created. Welcome, ' + res.user.name + '.'); } catch (ex) { showError(reg, ex.message); }
      });
    }
  }

  function enter(user, message) {
    App.setUser(user);
    location.hash = '#/' + defaultRoute();
    App.renderShell();
    App.pollNotifications();
    App.toast(message, 'success');
  }

  /* ------------------------------------------------------------ boot */
  function fatal(msg) {
    root.innerHTML = '<div class="auth-wrap"><div class="card auth-card"><h1>This page could not start</h1><p class="muted" style="margin-top:.6rem">' + esc(msg) + '</p><p class="small muted">If you are running the project locally, build it first with <code>mvn package</code> so that <code>web/js/hotel.js</code> exists.</p></div></div>';
  }

  var javaLoaded = false;
  App.boot = function (fresh) {
    try {
      var status = App.api('status');
      App.hotelName = status.hotelName || 'Hotel';
      App.currency = status.currency || '\u20B9';
      if (!status.setupDone) { App.hotelName = 'Hotel booking'; renderSetup(); return; }
      if (!fresh) { App.restoreSession(); }
      if (!App.user) { renderAuth('login'); return; }
      App.renderShell();
      App.pollNotifications();
    } catch (e) { fatal(e.message); }
  };

  App.setTheme(App.theme());
  App.syncSoundButton();
  App.loadJava().then(function () {
    javaLoaded = true;
    try { App.restore(); } catch (e) { App.clearAll(); }
    App.boot(false);
  }).catch(function (e) { fatal(e.message); });
  if (javaLoaded) { /* referenced for clarity: boot runs once the Java module is ready */ }
})();
