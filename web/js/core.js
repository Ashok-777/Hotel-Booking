/* Core: Java bridge, persistence, session, theme, sound, toasts, notifications, modals. */
(function () {
  'use strict';

  var App = (window.App = {});
  var KEY = 'hotelbooking.state.v1';
  var SESSION_KEY = 'hotelbooking.uid';
  var THEME_KEY = 'hotelbooking.theme';
  var MUTE_KEY = 'hotelbooking.muted';
  var SEEN_PREFIX = 'hotelbooking.seen.';

  App.user = null;
  App.currency = '\u20B9';
  App.hotelName = 'Hotel';
  App.unread = 0;
  App.notifItems = [];

  /* ------------------------------------------------------------ utils */
  App.esc = function (s) {
    return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
    });
  };
  App.$ = function (sel, root) { return (root || document).querySelector(sel); };
  App.$$ = function (sel, root) { return Array.prototype.slice.call((root || document).querySelectorAll(sel)); };
  App.reducedMotion = function () { return window.matchMedia && matchMedia('(prefers-reduced-motion: reduce)').matches; };

  function pad(n) { return (n < 10 ? '0' : '') + n; }
  App.localISO = function (d) { return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate()); };
  App.today = function () { return App.localISO(new Date()); };
  App.parseISO = function (iso) { return new Date(iso + 'T00:00:00Z'); };
  App.addDays = function (iso, n) {
    var d = App.parseISO(iso);
    d.setUTCDate(d.getUTCDate() + n);
    return d.getUTCFullYear() + '-' + pad(d.getUTCMonth() + 1) + '-' + pad(d.getUTCDate());
  };
  App.diffDays = function (a, b) { return Math.round((App.parseISO(b) - App.parseISO(a)) / 86400000); };
  App.fmtDate = function (iso) {
    return App.parseISO(iso).toLocaleDateString('en-GB', { weekday: 'short', day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC' });
  };
  App.fmtShort = function (iso) {
    return App.parseISO(iso).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', timeZone: 'UTC' });
  };
  App.fmtDay = function (iso) { return App.parseISO(iso).toLocaleDateString('en-GB', { weekday: 'short', timeZone: 'UTC' }); };
  App.fmtTime = function (ms) { return new Date(ms).toLocaleString('en-GB', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' }); };
  App.money = function (minor, forceCents) {
    var neg = minor < 0;
    var v = Math.abs(minor) / 100;
    var whole = Math.abs(minor) % 100 === 0 && !forceCents;
    var s = v.toLocaleString('en-IN', { minimumFractionDigits: whole ? 0 : 2, maximumFractionDigits: 2 });
    return (neg ? '-' : '') + App.currency + s;
  };
  App.toMinor = function (str) {
    var n = parseFloat(String(str).replace(/,/g, ''));
    return isNaN(n) ? NaN : Math.round(n * 100);
  };
  App.plural = function (n, one, many) { return n + ' ' + (n === 1 ? one : (many || one + 's')); };

  /* ------------------------------------------------------------ Java bridge */
  App.loadJava = function () {
    return new Promise(function (resolve, reject) {
      var s = document.createElement('script');
      s.src = 'js/hotel.js';
      s.onload = function () {
        try {
          if (!window.HotelJava && typeof window.main === 'function') { window.main([]); }
        } catch (e) { reject(e); return; }
        if (window.HotelJava && window.HotelJava.ready) { resolve(); } else { reject(new Error('The Java module loaded but did not start.')); }
      };
      s.onerror = function () { reject(new Error('js/hotel.js was not found.')); };
      document.head.appendChild(s);
    });
  };

  App.api = function (method, args) {
    var payload = Object.assign({}, args || {});
    payload._today = App.today();
    if (App.user && payload._uid == null) { payload._uid = App.user.id; }
    var res = JSON.parse(window.HotelJava.call(method, JSON.stringify(payload)));
    if (res.ok) {
      if (res.dirty) { App.persist(); setTimeout(App.pollNotifications, 0); }
      return res.data;
    }
    var err = new Error(res.error || 'Something went wrong');
    err.code = res.code;
    throw err;
  };

  App.persist = function () {
    try {
      var dump = JSON.parse(window.HotelJava.call('dump', '{}')).data;
      localStorage.setItem(KEY, dump);
    } catch (e) {
      App.toast('Could not save in this browser: ' + e.message, 'error');
    }
  };

  App.restore = function () {
    var saved = null;
    try { saved = localStorage.getItem(KEY); } catch (e) { /* storage blocked */ }
    if (saved) { App.api('load', { state: saved }); }
  };

  App.clearAll = function () {
    try { localStorage.removeItem(KEY); sessionStorage.removeItem(SESSION_KEY); } catch (e) { /* ignore */ }
  };

  /* ------------------------------------------------------------ session */
  App.setUser = function (u) {
    App.user = u;
    try {
      if (u) { sessionStorage.setItem(SESSION_KEY, String(u.id)); } else { sessionStorage.removeItem(SESSION_KEY); }
    } catch (e) { /* ignore */ }
  };
  App.restoreSession = function () {
    var id = null;
    try { id = sessionStorage.getItem(SESSION_KEY); } catch (e) { /* ignore */ }
    if (!id) { return; }
    try { App.user = { id: Number(id) }; App.user = App.api('me'); } catch (e) { App.user = null; }
  };
  App.isStaff = function () { return App.user && (App.user.role === 'ADMIN' || App.user.role === 'RECEPTIONIST'); };
  App.isAdmin = function () { return App.user && App.user.role === 'ADMIN'; };

  /* ------------------------------------------------------------ theme */
  App.theme = function () { return document.documentElement.getAttribute('data-theme') || 'light'; };
  App.setTheme = function (t) {
    document.documentElement.setAttribute('data-theme', t);
    try { localStorage.setItem(THEME_KEY, t); } catch (e) { /* ignore */ }
    var m = document.querySelector('meta[name="theme-color"]');
    if (m) { m.setAttribute('content', t === 'dark' ? '#0b1a21' : '#f4f7f6'); }
    App.$$('[data-theme-toggle]').forEach(function (b) {
      b.setAttribute('aria-pressed', String(t === 'dark'));
      b.setAttribute('title', t === 'dark' ? 'Switch to light mode' : 'Switch to dark mode');
    });
    document.dispatchEvent(new CustomEvent('themechange'));
  };
  App.toggleTheme = function () { App.setTheme(App.theme() === 'dark' ? 'light' : 'dark'); App.sound.play('click'); };

  /* ------------------------------------------------------------ sound (Web Audio, no files) */
  var Sound = (App.sound = {
    ctx: null,
    muted: (function () { try { return localStorage.getItem(MUTE_KEY) === '1'; } catch (e) { return false; } })(),
    ensure: function () {
      if (!this.ctx) {
        var C = window.AudioContext || window.webkitAudioContext;
        if (!C) { return null; }
        this.ctx = new C();
      }
      if (this.ctx.state === 'suspended') { this.ctx.resume(); }
      return this.ctx;
    },
    tone: function (freq, start, dur, type, vol) {
      var c = this.ctx;
      var o = c.createOscillator();
      var g = c.createGain();
      o.type = type || 'sine';
      o.frequency.setValueAtTime(freq, start);
      g.gain.setValueAtTime(0.0001, start);
      g.gain.exponentialRampToValueAtTime(vol || 0.07, start + 0.015);
      g.gain.exponentialRampToValueAtTime(0.0001, start + dur);
      o.connect(g); g.connect(c.destination);
      o.start(start); o.stop(start + dur + 0.02);
    },
    play: function (name) {
      if (this.muted) { return; }
      var c = this.ensure();
      if (!c || c.state !== 'running') { return; }
      var t = c.currentTime;
      switch (name) {
        case 'success': this.tone(523.25, t, 0.14); this.tone(659.25, t + 0.1, 0.14); this.tone(783.99, t + 0.2, 0.26); break;
        case 'error': this.tone(196, t, 0.18, 'triangle', 0.09); this.tone(155.56, t + 0.14, 0.28, 'triangle', 0.09); break;
        case 'warning': this.tone(440, t, 0.12, 'triangle'); this.tone(440, t + 0.16, 0.12, 'triangle'); break;
        case 'notify': this.tone(880, t, 0.1); this.tone(1174.66, t + 0.09, 0.2); break;
        case 'cancel': this.tone(440, t, 0.12); this.tone(329.63, t + 0.1, 0.22); break;
        default: this.tone(660, t, 0.05, 'sine', 0.035);
      }
    },
    toggle: function () {
      this.muted = !this.muted;
      try { localStorage.setItem(MUTE_KEY, this.muted ? '1' : '0'); } catch (e) { /* ignore */ }
      App.syncSoundButton();
      if (!this.muted) { this.play('notify'); }
    }
  });
  App.syncSoundButton = function () {
    App.$$('[data-sound-toggle]').forEach(function (b) {
      b.setAttribute('aria-pressed', String(!Sound.muted));
      b.setAttribute('title', Sound.muted ? 'Turn sounds on' : 'Turn sounds off');
      b.classList.toggle('is-off', Sound.muted);
    });
  };
  // Browsers only allow audio after a user gesture, so wake the context on first interaction.
  ['pointerdown', 'keydown'].forEach(function (ev) {
    window.addEventListener(ev, function () { Sound.ensure(); }, { once: true, passive: true });
  });

  /* ------------------------------------------------------------ toasts */
  var ICONS = {
    success: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 12.5l4.5 4.5L19 7.5" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"/></svg>',
    error: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 6l12 12M18 6L6 18" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"/></svg>',
    warning: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 7v6m0 4h.01" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linecap="round"/></svg>',
    info: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 11v6m0-10h.01" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linecap="round"/></svg>'
  };
  App.toast = function (text, type, opts) {
    type = type || 'info';
    opts = opts || {};
    var root = document.getElementById('toasts');
    if (!root) { return; }
    var el = document.createElement('div');
    el.className = 'toast toast-' + type;
    el.setAttribute('role', type === 'error' ? 'alert' : 'status');
    el.innerHTML = '<span class="toast-icon">' + (ICONS[type] || ICONS.info) + '</span><div class="toast-body">' +
      (opts.title ? '<strong>' + App.esc(opts.title) + '</strong>' : '') + '<span>' + App.esc(text) + '</span></div>' +
      '<button class="toast-close" aria-label="Dismiss">&times;</button><i class="toast-timer"></i>';
    root.appendChild(el);
    while (root.children.length > 4) { root.removeChild(root.firstChild); }
    var life = opts.duration || 5200;
    el.querySelector('.toast-timer').style.animationDuration = life + 'ms';
    var done = false;
    function close() {
      if (done) { return; }
      done = true;
      el.classList.add('leaving');
      setTimeout(function () { if (el.parentNode) { el.parentNode.removeChild(el); } }, 220);
    }
    el.addEventListener('click', close);
    setTimeout(close, life);
    if (!opts.silent) { Sound.play(type === 'error' ? 'error' : type === 'warning' ? 'warning' : type === 'success' ? 'success' : 'notify'); }
  };
  App.fail = function (e) {
    App.toast(e && e.message ? e.message : String(e), 'error');
  };

  /* ------------------------------------------------------------ notifications */
  var SYSTEM_OK = typeof Notification !== 'undefined';
  App.systemPermission = function () { return SYSTEM_OK ? Notification.permission : 'unsupported'; };
  App.requestSystemNotifications = function () {
    if (!SYSTEM_OK) { App.toast('This browser does not support system notifications.', 'warning'); return; }
    Notification.requestPermission().then(function (p) {
      if (p === 'granted') { App.toast('You will get alerts even when this tab is in the background.', 'success'); }
      else { App.toast('System notifications stay off. In-app alerts still work.', 'info'); }
      App.renderNotifPanel();
    });
  };
  App.pollNotifications = function () {
    if (!App.user || !window.HotelJava) { return; }
    var data;
    try { data = App.api('notifications'); } catch (e) { return; }
    App.unread = data.unread;
    App.notifItems = data.items;
    var key = SEEN_PREFIX + App.user.id;
    var seen = -1;
    try { seen = Number(localStorage.getItem(key)); if (isNaN(seen)) { seen = -1; } if (localStorage.getItem(key) == null) { seen = -1; } } catch (e) { /* ignore */ }
    var maxId = 0;
    data.items.forEach(function (n) { if (n.id > maxId) { maxId = n.id; } });
    if (seen < 0) {
      // First sign-in on this browser: do not replay history as toasts.
      seen = maxId;
    }
    var fresh = data.items.filter(function (n) { return n.id > seen && !n.read; }).sort(function (a, b) { return a.id - b.id; });
    fresh.slice(-3).forEach(function (n) {
      App.toast(n.text, n.type, { title: n.title, silent: true, duration: 6500 });
      if (SYSTEM_OK && Notification.permission === 'granted' && document.hidden) {
        try { new Notification(n.title, { body: n.text }); } catch (e) { /* ignore */ }
      }
    });
    if (fresh.length) {
      var last = fresh[fresh.length - 1];
      Sound.play(last.type === 'warning' ? 'warning' : last.type === 'success' ? 'success' : 'notify');
    }
    try { localStorage.setItem(key, String(Math.max(seen, maxId))); } catch (e) { /* ignore */ }
    App.syncBell();
    App.renderNotifPanel();
  };
  App.syncBell = function () {
    App.$$('[data-bell-count]').forEach(function (b) {
      b.textContent = App.unread > 99 ? '99+' : String(App.unread);
      b.hidden = App.unread === 0;
    });
  };
  App.renderNotifPanel = function () {
    var panel = document.getElementById('notif-list');
    if (!panel) { return; }
    var perm = App.systemPermission();
    var html = '';
    if (perm === 'default') {
      html += '<div class="notif-perm"><span>Get alerts when this tab is in the background.</span><button class="btn btn-sm" data-act="enable-system-notif">Turn on</button></div>';
    }
    if (!App.notifItems.length) {
      html += '<p class="notif-empty">Nothing yet. Booking updates, waitlist offers and check-ins show up here.</p>';
    } else {
      html += App.notifItems.map(function (n) {
        return '<li class="notif-item' + (n.read ? '' : ' unread') + ' t-' + App.esc(n.type) + '"><strong>' + App.esc(n.title) + '</strong><span>' + App.esc(n.text) + '</span><time>' + App.esc(App.fmtTime(n.createdAt)) + '</time></li>';
      }).join('');
      html = html.replace(/(<li)/, '<ul class="notif-ul">$1') + '</ul>';
    }
    panel.innerHTML = html;
  };
  App.markNotificationsRead = function () {
    try { App.api('markRead'); } catch (e) { /* ignore */ }
    App.pollNotifications();
  };

  // Another tab changed the saved data: reload it here and refresh.
  window.addEventListener('storage', function (e) {
    if (e.key !== KEY || !e.newValue || !window.HotelJava) { return; }
    try { App.api('load', { state: e.newValue }); } catch (err) { return; }
    App.pollNotifications();
    if (App.onExternalChange) { App.onExternalChange(); }
  });
  document.addEventListener('visibilitychange', function () { if (!document.hidden) { App.pollNotifications(); } });
  setInterval(function () { if (!document.hidden) { App.pollNotifications(); } }, 8000);

  /* ------------------------------------------------------------ modal */
  var modalStack = [];
  App.modal = function (opts) {
    var root = document.getElementById('modal-root');
    var prevFocus = document.activeElement;
    var wrap = document.createElement('div');
    wrap.className = 'modal-wrap';
    var titleId = 'm' + Math.random().toString(36).slice(2, 8);
    wrap.innerHTML = '<div class="modal-backdrop"></div><div class="modal ' + (opts.wide ? 'modal-wide ' : '') + (opts.cls || '') + '" role="dialog" aria-modal="true" aria-labelledby="' + titleId + '">' +
      '<header class="modal-head"><h2 id="' + titleId + '">' + App.esc(opts.title || '') + '</h2><button class="icon-btn modal-x" aria-label="Close">&times;</button></header>' +
      '<div class="modal-body">' + (opts.body || '') + '</div>' +
      ((opts.actions && opts.actions.length) ? '<footer class="modal-foot"></footer>' : '') + '</div>';
    root.appendChild(wrap);
    document.body.classList.add('modal-open');
    var api = { el: wrap, body: wrap.querySelector('.modal-body') };
    function close() {
      if (wrap.classList.contains('closing')) { return; }
      wrap.classList.add('closing');
      var idx = modalStack.indexOf(api);
      if (idx >= 0) { modalStack.splice(idx, 1); }
      setTimeout(function () {
        if (wrap.parentNode) { wrap.parentNode.removeChild(wrap); }
        if (!modalStack.length) { document.body.classList.remove('modal-open'); }
        if (prevFocus && prevFocus.focus) { try { prevFocus.focus(); } catch (e) { /* ignore */ } }
      }, App.reducedMotion() ? 0 : 160);
      if (opts.onClose) { opts.onClose(); }
    }
    api.close = close;
    wrap.querySelector('.modal-x').addEventListener('click', close);
    wrap.querySelector('.modal-backdrop').addEventListener('click', close);
    if (opts.actions && opts.actions.length) {
      var foot = wrap.querySelector('.modal-foot');
      opts.actions.forEach(function (a) {
        var b = document.createElement('button');
        b.type = 'button';
        b.className = 'btn ' + (a.cls || '');
        b.textContent = a.label;
        b.addEventListener('click', function () {
          if (a.close === false) { a.onClick && a.onClick(api, b); } else { if (!a.onClick || a.onClick(api, b) !== false) { close(); } }
        });
        foot.appendChild(b);
      });
    }
    modalStack.push(api);
    if (opts.onOpen) { opts.onOpen(api); }
    var focusEl = wrap.querySelector('[autofocus], input:not([type=hidden]), select, textarea') || wrap.querySelector('.btn-primary') || wrap.querySelector('.modal-x');
    setTimeout(function () { if (focusEl) { focusEl.focus(); } }, 30);
    return api;
  };
  App.closeModals = function () { modalStack.slice().forEach(function (m) { m.close(); }); };
  document.addEventListener('keydown', function (e) {
    if (e.key === 'Escape' && modalStack.length) { modalStack[modalStack.length - 1].close(); }
    if (e.key === 'Tab' && modalStack.length) {
      var m = modalStack[modalStack.length - 1].el.querySelector('.modal');
      var f = App.$$('a[href], button:not([disabled]), input:not([disabled]):not([type=hidden]), select, textarea, [tabindex]:not([tabindex="-1"])', m).filter(function (x) { return x.offsetParent !== null; });
      if (!f.length) { return; }
      var first = f[0], last = f[f.length - 1];
      if (e.shiftKey && document.activeElement === first) { e.preventDefault(); last.focus(); }
      else if (!e.shiftKey && document.activeElement === last) { e.preventDefault(); first.focus(); }
    }
  });
  App.confirm = function (opts) {
    return new Promise(function (resolve) {
      var answered = false;
      App.modal({
        title: opts.title, body: '<p class="confirm-text">' + opts.body + '</p>',
        actions: [
          { label: opts.cancel || 'Keep it', cls: 'btn-ghost', onClick: function () { answered = true; resolve(false); } },
          { label: opts.ok || 'Confirm', cls: opts.danger ? 'btn-danger' : 'btn-primary', onClick: function () { answered = true; resolve(true); } }
        ],
        onClose: function () { if (!answered) { resolve(false); } }
      });
    });
  };

  /* ------------------------------------------------------------ ripple + counters + download */
  document.addEventListener('pointerdown', function (e) {
    var b = e.target.closest && e.target.closest('.btn');
    if (!b || b.disabled || App.reducedMotion()) { return; }
    var r = b.getBoundingClientRect();
    var s = document.createElement('span');
    var size = Math.max(r.width, r.height);
    s.className = 'ripple';
    s.style.width = s.style.height = size + 'px';
    s.style.left = (e.clientX - r.left - size / 2) + 'px';
    s.style.top = (e.clientY - r.top - size / 2) + 'px';
    b.appendChild(s);
    setTimeout(function () { if (s.parentNode) { s.parentNode.removeChild(s); } }, 600);
  });
  App.countUp = function (el, to, fmt) {
    fmt = fmt || function (n) { return String(Math.round(n)); };
    if (App.reducedMotion() || to === 0) { el.textContent = fmt(to); return; }
    var start = performance.now(), dur = 700;
    function step(now) {
      var p = Math.min(1, (now - start) / dur);
      var eased = 1 - Math.pow(1 - p, 3);
      el.textContent = fmt(to * eased);
      if (p < 1) { requestAnimationFrame(step); } else { el.textContent = fmt(to); }
    }
    requestAnimationFrame(step);
  };
  App.download = function (filename, text, mime) {
    var blob = new Blob([text], { type: mime || 'text/plain' });
    var url = URL.createObjectURL(blob);
    var a = document.createElement('a');
    a.href = url; a.download = filename;
    document.body.appendChild(a); a.click();
    setTimeout(function () { URL.revokeObjectURL(url); a.remove(); }, 500);
  };
})();
