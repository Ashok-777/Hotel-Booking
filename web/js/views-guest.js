/* Guest-facing views and the pieces shared with staff: search, booking modal, booking cards, invoice. */
(function () {
  'use strict';
  var V = (App.views = App.views || {});
  var esc = App.esc;

  var ICON = {
    bed: '<svg viewBox="0 0 24 24"><path d="M3 18V7m0 8h18v3M21 15v-3a3 3 0 0 0-3-3h-8v6"/><circle cx="7" cy="11" r="1.6"/></svg>',
    cal: '<svg viewBox="0 0 24 24"><rect x="3.5" y="5" width="17" height="15" rx="2.5"/><path d="M3.5 10h17M8 3v4M16 3v4"/></svg>',
    list: '<svg viewBox="0 0 24 24"><path d="M8 6h12M8 12h12M8 18h12M4 6h.01M4 12h.01M4 18h.01"/></svg>',
    users: '<svg viewBox="0 0 24 24"><circle cx="9" cy="8" r="3.2"/><path d="M3 20c.5-3.4 3-5 6-5s5.5 1.6 6 5M16 5a3 3 0 0 1 0 6M18 15c1.8.5 3 2 3.3 5"/></svg>'
  };
  App.icons = ICON;

  App.emptyState = function (icon, title, text, action) {
    return '<div class="empty">' + (ICON[icon] || ICON.bed) + '<h3>' + esc(title) + '</h3><p>' + esc(text) + '</p>' + (action || '') + '</div>';
  };

  App.quoteHtml = function (q) {
    var li = q.lines.map(function (l) {
      return '<li class="' + esc(l.kind) + '"><span>' + esc(l.label) + '</span><span class="num">' + esc(App.money(l.amount, true)) + '</span></li>';
    }).join('');
    return '<ul class="lines">' + li + '</ul><div class="quote-total"><span>Total</span><span class="num">' + esc(App.money(q.total)) + '</span></div>' +
      '<p class="small muted" style="margin:.4rem 0 0">' + esc(App.money(q.perNight)) + ' per night, taxes included</p>';
  };

  function typeOptions(selected, anyLabel) {
    var types = App.api('listTypes');
    var html = anyLabel ? '<option value="0">' + esc(anyLabel) + '</option>' : '';
    types.forEach(function (t) {
      html += '<option value="' + t.id + '"' + (String(selected) === String(t.id) ? ' selected' : '') + '>' + esc(t.name) + '</option>';
    });
    return html;
  }

  /* ------------------------------------------------------------ search / new booking */
  V.search = function (root, opts) {
    opts = opts || {};
    var staff = !!opts.staff;
    var types = App.api('listTypes');
    var hasRooms = types.some(function (t) { return t.roomCount > 0; });
    var head = staff
      ? '<div class="page-head"><div><h1>New booking</h1><p>Search availability, then book for a guest at the desk or over the phone.</p></div></div>'
      : '<div class="page-head"><div><h1>Find a room</h1><p>Pick your dates to see live availability and the exact price, with every discount and surcharge itemised.</p></div></div>';
    if (!types.length || !hasRooms) {
      root.innerHTML = head + '<div class="card">' + (staff
        ? App.emptyState('bed', 'No rooms to book yet', 'Add a room type and at least one room first.', '<a class="btn btn-primary" href="#/rooms">Add rooms</a>')
        : App.emptyState('bed', 'No rooms available yet', 'This hotel has not listed any rooms. Please check back soon.')) + '</div>';
      return;
    }
    var today = App.today();
    var st = App.searchState = App.searchState || { checkIn: App.addDays(today, 1), checkOut: App.addDays(today, 2), guests: 2, typeId: 0, accessible: false };
    if (st.checkIn < today) { st.checkIn = App.addDays(today, 1); st.checkOut = App.addDays(today, 2); }

    root.innerHTML = head +
      '<form class="card" id="sf" novalidate><div class="row">' +
      '<div class="field"><label for="s-in">Check-in</label><input id="s-in" type="date" min="' + today + '" value="' + st.checkIn + '" required></div>' +
      '<div class="field"><label for="s-out">Check-out</label><input id="s-out" type="date" min="' + App.addDays(today, 1) + '" value="' + st.checkOut + '" required></div>' +
      '<div class="field"><label for="s-g">Guests</label><input id="s-g" type="number" min="1" max="10" value="' + st.guests + '"></div>' +
      '<div class="field"><label for="s-t">Room type</label><select id="s-t">' + typeOptions(st.typeId, 'Any type') + '</select></div>' +
      '</div><div class="inline" style="justify-content:space-between"><label class="check"><input id="s-a" type="checkbox"' + (st.accessible ? ' checked' : '') + '> Accessible rooms only</label>' +
      '<button class="btn btn-primary" type="submit">Search rooms</button></div></form>' +
      '<div id="s-results" class="stack" style="margin-top:1rem" aria-live="polite"></div>' +
      (staff ? '' : '<section id="s-deals" style="margin-top:2rem"></section>');

    var form = App.$('#sf', root);
    var inEl = App.$('#s-in', root), outEl = App.$('#s-out', root);
    var timer = null;
    function read() {
      st.checkIn = inEl.value; st.checkOut = outEl.value;
      st.guests = parseInt(App.$('#s-g', root).value, 10) || 1;
      st.typeId = parseInt(App.$('#s-t', root).value, 10) || 0;
      st.accessible = App.$('#s-a', root).checked;
    }
    function run() {
      read();
      var box = App.$('#s-results', root);
      try {
        var res = App.api('search', { checkIn: st.checkIn, checkOut: st.checkOut, guests: st.guests, typeId: st.typeId, accessible: st.accessible });
        renderResults(box, res);
      } catch (e) {
        box.innerHTML = '<div class="form-error" role="alert">' + esc(e.message) + '</div>';
      }
    }
    function renderResults(box, res) {
      if (!res.length) {
        box.innerHTML = '<div class="card">' + App.emptyState('bed', 'No room types fit this search', 'Try fewer guests, another room type or different dates.') + '</div>';
        return;
      }
      var nights = App.diffDays(st.checkIn, st.checkOut);
      box.innerHTML = res.map(function (r, i) {
        var t = r.type, q = r.quote, a = r.available;
        var avail = a === 0 ? '<span class="avail none">Fully booked for these dates</span>'
          : a <= 2 ? '<span class="avail low">Only ' + a + ' left</span>' : '<span class="avail ok">' + a + ' rooms available</span>';
        var amen = t.amenities.length ? '<ul class="amenities">' + t.amenities.map(function (x) { return '<li>' + esc(x) + '</li>'; }).join('') + '</ul>' : '';
        var deal = q.gapDeal ? '<div class="deal-banner">Gap-night deal: you save ' + esc(App.money(q.gapSavings)) + ' because this stay fills a short free window.</div>' : '';
        var action = a > 0
          ? '<button class="btn btn-primary btn-block" data-book="' + t.id + '">' + (staff ? 'Book this room' : 'Book now') + '</button>'
          : '<button class="btn btn-accent btn-block" data-wait="' + t.id + '">Join the waitlist</button><p class="small muted" style="margin:.5rem 0 0">We will book it for you automatically if a room frees up.</p>';
        return '<article class="card result" style="animation:pop .25s ease-out ' + (i * 60) + 'ms both"><div><h3>' + esc(t.name) + '</h3>' +
          '<p class="muted small" style="margin:.25rem 0 .5rem">Sleeps ' + t.capacity + ' &middot; ' + avail + '</p><p style="margin:0">' + esc(t.description) + '</p>' + amen + deal + '</div>' +
          '<div class="quote-box"><strong>' + App.plural(nights, 'night') + ', ' + esc(App.fmtShort(st.checkIn)) + ' to ' + esc(App.fmtShort(st.checkOut)) + '</strong>' +
          '<div style="margin-top:.6rem">' + App.quoteHtml(q) + '</div><div style="margin-top:.9rem">' + action + '</div></div></article>';
      }).join('');
    }
    form.addEventListener('submit', function (e) { e.preventDefault(); run(); });
    form.addEventListener('input', function (e) {
      if (e.target === inEl && outEl.value <= inEl.value && inEl.value) { outEl.value = App.addDays(inEl.value, 1); }
      outEl.min = inEl.value ? App.addDays(inEl.value, 1) : outEl.min;
      clearTimeout(timer); timer = setTimeout(run, 250);
    });
    root.addEventListener('click', function (e) {
      var b = e.target.closest('[data-book]'), w = e.target.closest('[data-wait]');
      if (b) { App.openBookModal({ typeId: +b.dataset.book, checkIn: st.checkIn, checkOut: st.checkOut, guests: st.guests, mode: 'book' }); }
      if (w) { App.openBookModal({ typeId: +w.dataset.wait, checkIn: st.checkIn, checkOut: st.checkOut, guests: st.guests, mode: 'wait' }); }
      var d = e.target.closest('[data-deal]');
      if (d) { var p = d.dataset.deal.split('|'); App.openBookModal({ typeId: +p[0], checkIn: p[1], checkOut: p[2], guests: 1, mode: 'book' }); }
    });
    run();
    if (!staff) { renderDeals(App.$('#s-deals', root)); }
  };

  function renderDeals(box) {
    var deals = App.api('gapDeals');
    if (!deals.length) { box.innerHTML = ''; return; }
    box.innerHTML = '<div class="card-head"><div><h2>Last-minute gap deals</h2><p class="muted small" style="margin:.2rem 0 0">Short free windows between other bookings, discounted so they do not go empty.</p></div></div>' +
      '<div class="grid grid-3">' + deals.map(function (d) {
        return '<article class="card"><span class="pill pill-deal">Save ' + esc(App.money(d.savings)) + '</span><h3 style="margin-top:.6rem">' + esc(d.type.name) + '</h3>' +
          '<p class="muted small">' + esc(App.fmtShort(d.checkIn)) + ' to ' + esc(App.fmtShort(d.checkOut)) + ' &middot; ' + App.plural(d.nights, 'night') + '</p>' +
          '<p class="num" style="font:800 1.3rem var(--font-head);margin:.3rem 0 .8rem">' + esc(App.money(d.quote.total)) + '</p>' +
          '<button class="btn btn-primary btn-block" data-deal="' + d.type.id + '|' + d.checkIn + '|' + d.checkOut + '">Book this deal</button></article>';
      }).join('') + '</div>';
  }

  /* ------------------------------------------------------------ book / waitlist modal */
  function guestPicker() {
    var guests = App.api('listGuests');
    var opts = guests.map(function (g) { return '<option value="' + g.id + '">' + esc(g.name) + ' (' + esc(g.email) + ')</option>'; }).join('');
    return '<div class="field"><label for="gp-sel">Guest</label><select id="gp-sel"><option value="new">New guest</option>' + opts + '</select></div>' +
      '<div id="gp-new"><div class="row"><div class="field"><label for="gp-name">Full name</label><input id="gp-name" maxlength="60"></div>' +
      '<div class="field"><label for="gp-email">Email</label><input id="gp-email" type="email" maxlength="80"></div></div>' +
      '<div class="field"><label for="gp-phone">Phone (optional)</label><input id="gp-phone" type="tel" maxlength="20"></div></div>';
  }

  App.openBookModal = function (o) {
    var staff = App.isStaff();
    var wait = o.mode === 'wait';
    var quote;
    try { quote = App.api('quote', { typeId: o.typeId, checkIn: o.checkIn, checkOut: o.checkOut, guests: o.guests }); }
    catch (e) { App.fail(e); return; }
    if (!wait && quote.available === 0) { App.toast('Someone just booked the last room. Try the waitlist.', 'warning'); return; }
    var type = App.api('listTypes').filter(function (t) { return t.id === o.typeId; })[0];
    var body = '<p><strong>' + esc(type.name) + '</strong><br><span class="muted">' + esc(App.fmtDate(o.checkIn)) + ' to ' + esc(App.fmtDate(o.checkOut)) + ' &middot; ' + App.plural(quote.quote.nights, 'night') + ' &middot; ' + App.plural(o.guests, 'guest') + '</span></p>' +
      (wait ? '<p class="muted small">No room is free for these dates. Join the waitlist and the first room that opens up is booked for you automatically at the price then.</p>' : '<div class="quote-box">' + App.quoteHtml(quote.quote) + '</div>') +
      (staff ? '<div style="margin-top:1rem">' + guestPicker() + '</div>' : '') +
      (wait ? '' : '<div class="field" style="margin-top:1rem"><label for="bk-note">Requests (optional)</label><textarea id="bk-note" maxlength="300" placeholder="Late arrival, quiet room, extra pillows"></textarea></div>') +
      '<div class="form-error" id="bk-err" hidden></div>';
    App.modal({
      title: wait ? 'Join the waitlist' : 'Confirm your booking', body: body,
      onOpen: function (m) {
        var sel = App.$('#gp-sel', m.el);
        if (sel) { sel.addEventListener('change', function () { App.$('#gp-new', m.el).hidden = sel.value !== 'new'; }); }
      },
      actions: [
        { label: 'Cancel', cls: 'btn-ghost' },
        {
          label: wait ? 'Join waitlist' : (staff ? 'Create booking' : 'Confirm booking'), cls: 'btn-primary', close: false,
          onClick: function (m, btn) {
            var err = App.$('#bk-err', m.el);
            err.hidden = true;
            var args = { typeId: o.typeId, checkIn: o.checkIn, checkOut: o.checkOut, guests: o.guests };
            try {
              if (staff) {
                var sel = App.$('#gp-sel', m.el);
                if (sel.value === 'new') {
                  var g = App.api('createGuest', { name: App.$('#gp-name', m.el).value, email: App.$('#gp-email', m.el).value, phone: App.$('#gp-phone', m.el).value });
                  args.guestId = g.id;
                } else { args.guestId = +sel.value; }
              }
              var noteEl = App.$('#bk-note', m.el);
              if (noteEl) { args.note = noteEl.value; }
              btn.disabled = true;
              var res = App.api(wait ? 'joinWaitlist' : 'book', args);
              m.close();
              if (wait) { App.toast('You are on the waitlist.', 'success'); }
              else { App.toast('Booking ' + res.code + ' confirmed.', 'success'); }
              if (App.refresh) { App.refresh(wait ? null : 'booked'); }
            } catch (e) {
              btn.disabled = false;
              err.textContent = e.message; err.hidden = false;
              App.sound.play('error');
            }
          }
        }
      ]
    });
  };

  /* ------------------------------------------------------------ booking cards (guest and staff) */
  App.bookingCard = function (b, staff) {
    var showLines = b.status === 'CANCELLED' && b.refund > 0
      ? '<span>Refunded <b>' + esc(App.money(b.refund)) + '</b></span>' : '';
    var actions = [];
    if (b.status === 'CONFIRMED') {
      if (staff) { actions.push('<button class="btn btn-sm btn-primary" data-act="checkin" data-id="' + b.id + '">Check in</button>'); }
      actions.push('<button class="btn btn-sm" data-act="modify" data-id="' + b.id + '">Change dates</button>');
      actions.push('<button class="btn btn-sm btn-ghost" data-act="cancel" data-id="' + b.id + '">Cancel</button>');
    }
    if (b.status === 'CHECKED_IN' && staff) {
      actions.push('<button class="btn btn-sm btn-primary" data-act="checkout" data-id="' + b.id + '">Check out</button>');
    }
    if (staff && (b.status === 'CHECKED_IN' || b.status === 'CONFIRMED')) {
      actions.push('<button class="btn btn-sm" data-act="extra" data-id="' + b.id + '">Add charge</button>');
    }
    actions.push('<button class="btn btn-sm btn-ghost" data-act="invoice" data-id="' + b.id + '">' + (b.status === 'CHECKED_OUT' ? 'Invoice' : 'Details') + '</button>');
    return '<article class="card booking"><div class="booking-top"><div class="inline"><span class="keytag" title="Booking code">' + esc(b.code) + '</span><span class="pill pill-' + b.status + '">' + esc(b.status.replace('_', ' ').toLowerCase().replace(/^./, function (c) { return c.toUpperCase(); })) + '</span>' +
      (b.gapDeal ? '<span class="pill pill-deal">Gap deal</span>' : '') + (b.source === 'WAITLIST' ? '<span class="pill pill-deal">From waitlist</span>' : '') + '</div>' +
      '<strong class="num" style="font:800 1.2rem var(--font-head)">' + esc(App.money(b.grandTotal)) + '</strong></div>' +
      '<div class="booking-meta"><span><b>' + esc(b.typeName) + '</b>, room ' + esc(b.roomNumber) + '</span>' +
      (staff && b.guest ? '<span>Guest <b>' + esc(b.guest.name) + '</b></span>' : '') +
      '<span><b>' + esc(App.fmtShort(b.checkIn)) + '</b> to <b>' + esc(App.fmtShort(b.checkOut)) + '</b> (' + App.plural(b.nights, 'night') + ')</span><span>' + App.plural(b.guests, 'guest') + '</span>' + showLines + '</div>' +
      (b.note ? '<p class="small muted" style="margin:0">Request: ' + esc(b.note) + '</p>' : '') +
      '<div class="booking-actions">' + actions.join('') + '</div></article>';
  };

  function findBooking(id) {
    var list = App.isStaff() ? App.api('allBookings', {}) : App.api('myBookings');
    return list.filter(function (b) { return b.id === id; })[0];
  }

  App.bindBookingActions = function (root, staff) {
    root.addEventListener('click', function (e) {
      var btn = e.target.closest('[data-act]');
      if (!btn || !btn.dataset.id) { return; }
      var id = +btn.dataset.id, act = btn.dataset.act;
      var b = findBooking(id);
      if (!b) { App.toast('That booking no longer exists.', 'error'); return; }
      try {
        if (act === 'cancel') {
          App.confirm({ title: 'Cancel booking ' + b.code + '?', ok: 'Cancel booking', danger: true,
            body: 'You will get <strong>' + b.refundPercentIfCancelled + '%</strong> of ' + esc(App.money(b.total)) + ' back (' + esc(App.money(Math.round(b.total * b.refundPercentIfCancelled / 100))) + '). Refunds are 100% a week before arrival, 50% from two days before, then none.' })
            .then(function (yes) {
              if (!yes) { return; }
              try { App.api('cancel', { id: id }); App.toast('Booking ' + b.code + ' cancelled.', 'warning'); App.sound.play('cancel'); App.refresh(); } catch (er) { App.fail(er); }
            });
        } else if (act === 'modify') { openModify(b);
        } else if (act === 'invoice') { App.openInvoice(id);
        } else if (act === 'checkin') { App.api('checkIn', { id: id }); App.toast(b.guest.name + ' is checked in to room ' + b.roomNumber + '.', 'success'); App.refresh();
        } else if (act === 'checkout') { App.api('checkOut', { id: id }); App.toast('Checked out. The room is free again.', 'success'); App.refresh(); App.openInvoice(id);
        } else if (act === 'extra') { openExtra(b); }
      } catch (er) { App.fail(er); }
    });
  };

  function openModify(b) {
    var today = App.today();
    App.modal({
      title: 'Change dates for ' + b.code,
      body: '<p class="muted small">Current stay: ' + esc(App.fmtDate(b.checkIn)) + ' to ' + esc(App.fmtDate(b.checkOut)) + '. The price is recalculated for the new dates.</p>' +
        '<div class="row"><div class="field"><label for="m-in">Check-in</label><input id="m-in" type="date" min="' + today + '" value="' + b.checkIn + '"></div>' +
        '<div class="field"><label for="m-out">Check-out</label><input id="m-out" type="date" min="' + App.addDays(today, 1) + '" value="' + b.checkOut + '"></div></div><div class="form-error" id="m-err" hidden></div>',
      actions: [{ label: 'Keep current dates', cls: 'btn-ghost' }, {
        label: 'Save new dates', cls: 'btn-primary', close: false,
        onClick: function (m, btn) {
          try {
            var res = App.api('modify', { id: b.id, checkIn: App.$('#m-in', m.el).value, checkOut: App.$('#m-out', m.el).value });
            m.close(); App.toast('Dates updated. New total ' + App.money(res.total) + '.', 'success'); App.refresh();
          } catch (e) { var err = App.$('#m-err', m.el); err.textContent = e.message; err.hidden = false; App.sound.play('error'); }
        }
      }]
    });
  }

  function openExtra(b) {
    App.modal({
      title: 'Add a charge to ' + b.code,
      body: '<div class="field"><label for="x-d">What was it for?</label><input id="x-d" maxlength="60" placeholder="Minibar, laundry, airport pickup"></div>' +
        '<div class="field"><label for="x-a">Amount (' + esc(App.currency) + ')</label><input id="x-a" type="number" min="1" step="0.01" inputmode="decimal"></div><div class="form-error" id="x-err" hidden></div>',
      actions: [{ label: 'Cancel', cls: 'btn-ghost' }, {
        label: 'Add charge', cls: 'btn-primary', close: false,
        onClick: function (m) {
          try {
            var amt = App.toMinor(App.$('#x-a', m.el).value);
            if (isNaN(amt)) { throw new Error('Enter an amount'); }
            App.api('addExtra', { id: b.id, description: App.$('#x-d', m.el).value, amount: amt });
            m.close(); App.toast('Charge added.', 'success'); App.refresh();
          } catch (e) { var err = App.$('#x-err', m.el); err.textContent = e.message; err.hidden = false; }
        }
      }]
    });
  }

  App.openInvoice = function (id) {
    var inv;
    try { inv = App.api('invoice', { id: id }); } catch (e) { App.fail(e); return; }
    var rows = inv.lines.map(function (l) { return '<tr><td>' + esc(l.label) + '</td><td class="right num">' + esc(App.money(l.amount, true)) + '</td></tr>'; }).join('');
    rows += inv.extras.map(function (l) { return '<tr><td>' + esc(l.label) + '</td><td class="right num">' + esc(App.money(l.amount, true)) + '</td></tr>'; }).join('');
    var body = '<div class="invoice"><div class="inline" style="justify-content:space-between"><h3>' + esc(inv.hotel.name) + '</h3><span class="keytag">' + esc(inv.code) + '</span></div>' +
      '<p style="margin:.4rem 0 0"><strong>' + esc(inv.guest ? inv.guest.name : '') + '</strong><br><span style="color:#566b72">' + esc(inv.guest ? inv.guest.email : '') + '</span></p>' +
      '<p style="margin:.6rem 0 0;color:#566b72">' + esc(inv.typeName) + ', room ' + esc(inv.roomNumber) + '<br>' + esc(App.fmtDate(inv.checkIn)) + ' (from ' + esc(inv.hotel.checkInTime) + ') to ' + esc(App.fmtDate(inv.checkOut)) + ' (until ' + esc(inv.hotel.checkOutTime) + ')' +
      (inv.actualCheckOut ? '<br>Left early on ' + esc(App.fmtDate(inv.actualCheckOut)) : '') + '</p>' +
      '<table><thead><tr><th>Item</th><th class="right">Amount</th></tr></thead><tbody>' + rows + '<tr class="total"><td>Total due</td><td class="right num">' + esc(App.money(inv.grandTotal, true)) + '</td></tr></tbody></table>' +
      (inv.status === 'CANCELLED' ? '<p>Cancelled. Refund issued: <strong>' + esc(App.money(inv.refund, true)) + '</strong></p>' : '') +
      '<p style="margin:0;color:#566b72;font-size:.85rem">Status: ' + esc(inv.status.replace('_', ' ').toLowerCase()) + '. Issued ' + esc(App.fmtDate(inv.issuedOn)) + '. Prices include ' + inv.hotel.taxPercent + '% tax.</p></div>';
    App.modal({ title: inv.status === 'CHECKED_OUT' ? 'Invoice' : 'Booking details', body: body, wide: true,
      actions: [{ label: 'Close', cls: 'btn-ghost' }, { label: 'Print', cls: 'btn-primary', close: false, onClick: function () { window.print(); } }] });
  };

  /* ------------------------------------------------------------ my trips */
  V.trips = function (root) {
    var bookings = App.api('myBookings');
    var waits = App.api('myWaitlist').filter(function (w) { return w.status === 'WAITING'; });
    var html = '<div class="page-head"><div><h1>My trips</h1><p>Your bookings and waitlist requests. Cancel or change dates while a stay is still upcoming.</p></div><a class="btn btn-primary" href="#/search">Find a room</a></div>';
    var upcoming = bookings.filter(function (b) { return b.status === 'CONFIRMED' || b.status === 'CHECKED_IN'; }).reverse();
    var past = bookings.filter(function (b) { return b.status === 'CHECKED_OUT' || b.status === 'CANCELLED'; });
    if (!bookings.length && !waits.length) {
      html += '<div class="card">' + App.emptyState('cal', 'No trips yet', 'When you book a room it shows up here with its booking code.', '<a class="btn btn-primary" href="#/search">Find a room</a>') + '</div>';
    }
    if (upcoming.length) { html += '<h2 style="margin:1.2rem 0 .8rem">Upcoming and current</h2><div class="stack">' + upcoming.map(function (b) { return App.bookingCard(b, false); }).join('') + '</div>'; }
    if (waits.length) {
      html += '<h2 style="margin:1.8rem 0 .8rem">On the waitlist</h2><div class="stack">' + waits.map(function (w) {
        return '<article class="card inline" style="justify-content:space-between"><div><strong>' + esc(w.typeName) + '</strong><br><span class="muted small">' + esc(App.fmtShort(w.checkIn)) + ' to ' + esc(App.fmtShort(w.checkOut)) + ' &middot; ' + App.plural(w.guests, 'guest') + '</span></div>' +
          '<div class="inline"><span class="pill pill-WAITING">Waiting</span><button class="btn btn-sm btn-ghost" data-leave="' + w.id + '">Leave waitlist</button></div></article>';
      }).join('') + '</div>';
    }
    if (past.length) { html += '<h2 style="margin:1.8rem 0 .8rem">Past stays and cancellations</h2><div class="stack">' + past.map(function (b) { return App.bookingCard(b, false); }).join('') + '</div>'; }
    root.innerHTML = html;
    App.bindBookingActions(root, false);
    root.addEventListener('click', function (e) {
      var l = e.target.closest('[data-leave]');
      if (!l) { return; }
      try { App.api('cancelWaitlist', { id: +l.dataset.leave }); App.toast('You left the waitlist.', 'info'); App.refresh(); } catch (er) { App.fail(er); }
    });
  };
})();
