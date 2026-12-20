/* Staff views: dashboard, timeline calendar, bookings, rooms, guests, waitlist, settings. */
(function () {
  'use strict';
  var V = (App.views = App.views || {});
  var esc = App.esc;

  function skeleton() {
    return '<div class="stats">' + '<div class="stat"><div class="skeleton" style="height:34px"></div></div>'.repeat(4) + '</div><div class="card"><div class="skeleton" style="height:200px"></div></div>';
  }

  /* ------------------------------------------------------------ dashboard */
  V.dashboard = function (root) {
    var d = App.api('dashboard');
    var head = '<div class="page-head"><div><h1>Dashboard</h1><p>How full the hotel is, what is arriving and leaving today, and where the money comes from.</p></div><a class="btn btn-primary" href="#/new">New booking</a></div>';
    if (!d.rooms) {
      root.innerHTML = head + '<div class="card">' + App.emptyState('bed', 'No rooms yet', 'Add your first room type and rooms. The dashboard fills in as bookings arrive.', '<a class="btn btn-primary" href="#/rooms">Add your first room</a>') + '</div>';
      return;
    }
    root.innerHTML = head +
      '<div class="stats">' +
      '<div class="stat accent"><div class="value" data-count="' + d.occupancyPercent + '" data-suffix="%">0%</div><div class="label">Occupied tonight (' + d.occupiedToday + ' of ' + d.activeRooms + ' rooms)</div></div>' +
      '<div class="stat"><div class="value" data-count="' + d.arrivalsToday + '">0</div><div class="label">Arriving today</div></div>' +
      '<div class="stat"><div class="value" data-count="' + d.inHouse + '">0</div><div class="label">Guests in house</div></div>' +
      '<div class="stat"><div class="value" data-count="' + d.departuresToday + '">0</div><div class="label">Leaving today</div></div>' +
      '</div><div class="stats">' +
      '<div class="stat"><div class="value" data-money="' + d.revenueBooked + '">0</div><div class="label">Revenue booked</div></div>' +
      '<div class="stat"><div class="value" data-money="' + d.revenueRealized + '">0</div><div class="label">Collected from checked-out stays</div></div>' +
      '<div class="stat"><div class="value" data-money="' + d.averageNightlyRate + '">0</div><div class="label">Average rate per night</div></div>' +
      '<div class="stat"><div class="value" data-count="' + d.waitlistWaiting + '">0</div><div class="label">On the waitlist' + (d.gapDeals ? ' &middot; ' + d.gapDeals + ' gap deals open' : '') + '</div></div>' +
      '</div>' +
      '<div class="grid grid-2"><section class="card"><div class="card-head"><h2>Rooms booked per day</h2><span class="muted small">Last 7 days to next 14</span></div><div id="ch-occ"></div></section>' +
      '<section class="card"><div class="card-head"><h2>Revenue by room type</h2></div><div id="ch-rev"></div>' +
      '<h3 style="margin:1.4rem 0 .6rem;font-size:1rem">Bookings by status</h3><div id="ch-status" class="inline"></div></section></div>';
    App.$$('[data-count]', root).forEach(function (el) {
      var suffix = el.dataset.suffix || '';
      App.countUp(el, +el.dataset.count, function (n) { return Math.round(n) + suffix; });
    });
    App.$$('[data-money]', root).forEach(function (el) { App.countUp(el, +el.dataset.money, function (n) { return App.money(Math.round(n)); }); });
    App.charts.occupancy(App.$('#ch-occ', root), d.occupancySeries, d.activeRooms);
    if (d.revenueByType.length) {
      App.charts.hbars(App.$('#ch-rev', root), d.revenueByType.map(function (r) { return { label: r.name, value: r.revenue, text: App.money(r.revenue) }; }));
    } else { App.$('#ch-rev', root).innerHTML = '<p class="muted">No room types yet.</p>'; }
    var labels = { CONFIRMED: 'Upcoming', CHECKED_IN: 'In house', CHECKED_OUT: 'Completed', CANCELLED: 'Cancelled' };
    App.$('#ch-status', root).innerHTML = Object.keys(labels).map(function (k) { return '<span class="pill pill-' + k + '">' + labels[k] + ': ' + d.statusCounts[k] + '</span>'; }).join('');
  };

  /* ------------------------------------------------------------ calendar (tide chart) */
  var calStart = null;
  V.calendar = function (root) {
    var DAYS = window.innerWidth < 700 ? 10 : 21;
    if (!calStart) { calStart = App.addDays(App.today(), -2); }
    var cal = App.api('calendar', { start: calStart, days: DAYS });
    var head = '<div class="page-head"><div><h1>Room calendar</h1><p>Every room across the next weeks. Click a booking for details. Hatched rooms are under maintenance.</p></div>' +
      '<div class="inline"><button class="btn btn-sm" data-nav="-7" aria-label="Back one week">&lsaquo; Week</button><button class="btn btn-sm" data-nav="0">Today</button><button class="btn btn-sm" data-nav="7" aria-label="Forward one week">Week &rsaquo;</button></div></div>';
    if (!cal.rooms.length) {
      root.innerHTML = head + '<div class="card">' + App.emptyState('cal', 'No rooms to show', 'Add rooms and the calendar will show each one as a row.', '<a class="btn btn-primary" href="#/rooms">Add rooms</a>') + '</div>';
      return;
    }
    var days = [];
    for (var i = 0; i < DAYS; i++) { days.push(App.addDays(cal.start, i)); }
    var hd = '<div class="tl-head"><div>Room</div>' + days.map(function (d) {
      var dow = App.parseISO(d).getUTCDay();
      return '<div class="' + ((dow === 5 || dow === 6) ? 'wk ' : '') + (d === cal.today ? 'today' : '') + '">' + esc(App.fmtDay(d)) + '<b>' + App.parseISO(d).getUTCDate() + '</b>' + (App.parseISO(d).getUTCDate() === 1 || d === cal.start ? esc(App.parseISO(d).toLocaleDateString('en-GB', { month: 'short', timeZone: 'UTC' })) : '&nbsp;') + '</div>';
    }).join('') + '</div>';
    var rows = cal.rooms.map(function (r) {
      var cells = days.map(function (d) {
        var dow = App.parseISO(d).getUTCDay();
        return '<div class="tl-cell' + ((dow === 5 || dow === 6) ? ' wk' : '') + (d === cal.today ? ' today' : '') + '"></div>';
      }).join('');
      var bars = r.bookings.map(function (b) {
        var s = App.diffDays(cal.start, b.checkIn) + 0.5, e = App.diffDays(cal.start, b.checkOut) + 0.5;
        var from = Math.max(s, 0), to = Math.min(e, DAYS);
        return '<button class="tl-bar ' + esc(b.status) + (b.gapDeal ? ' gap' : '') + '" style="left:calc(var(--label) + ' + from + ' * var(--cell) + 2px);width:calc(' + (to - from) + ' * var(--cell) - 4px)" data-bid="' + b.id + '" title="' + esc(b.guest + ', ' + b.code) + '">' + esc(b.guest) + '</button>';
      }).join('');
      return '<div class="tl-row' + (r.status === 'MAINTENANCE' ? ' maint' : '') + '"><div class="tl-room"><b>' + esc(r.number) + '</b><small>' + esc(r.typeName) + (r.status === 'MAINTENANCE' ? ' &middot; maintenance' : '') + '</small></div>' + cells + bars + '</div>';
    }).join('');
    root.innerHTML = head + '<div class="timeline"><div class="tl-grid" style="--days:' + DAYS + '">' + hd + rows + '</div></div>' +
      '<div class="legend" style="margin-top:.9rem"><span><i style="background:var(--brand)"></i>Upcoming</span><span><i style="background:var(--ok)"></i>In house</span><span><i style="background:#7c929a"></i>Checked out</span><span><i style="background:var(--accent)"></i>Gap deal</span></div>';
    root.onclick = function (e) {
      var n = e.target.closest('[data-nav]');
      if (n) { calStart = n.dataset.nav === '0' ? App.addDays(App.today(), -2) : App.addDays(calStart, +n.dataset.nav); App.refresh(); return; }
      var b = e.target.closest('[data-bid]');
      if (b) { App.openInvoice(+b.dataset.bid); }
    };
  };

  /* ------------------------------------------------------------ bookings */
  var bookingFilter = 'today';
  V.bookings = function (root) {
    var all = App.api('allBookings', {});
    var today = App.today();
    var filters = {
      today: ['Today', function (b) { return (b.status === 'CONFIRMED' && b.checkIn === today) || (b.status === 'CHECKED_IN'); }],
      upcoming: ['Upcoming', function (b) { return b.status === 'CONFIRMED'; }],
      past: ['Completed', function (b) { return b.status === 'CHECKED_OUT'; }],
      cancelled: ['Cancelled', function (b) { return b.status === 'CANCELLED'; }],
      all: ['All', function () { return true; }]
    };
    var q = (App.bookingQuery || '').toLowerCase();
    var list = all.filter(filters[bookingFilter][1]).filter(function (b) {
      return !q || (b.code + ' ' + (b.guest ? b.guest.name + ' ' + b.guest.email : '') + ' ' + b.roomNumber).toLowerCase().indexOf(q) >= 0;
    });
    var tabs = Object.keys(filters).map(function (k) {
      var count = all.filter(filters[k][1]).length;
      return '<button role="tab" data-f="' + k + '" aria-selected="' + (k === bookingFilter) + '">' + filters[k][0] + ' <span class="muted">' + count + '</span></button>';
    }).join('');
    root.innerHTML = '<div class="page-head"><div><h1>Bookings</h1><p>Check guests in and out, add charges, change dates or cancel.</p></div><div class="inline"><button class="btn" id="csv">Export CSV</button><a class="btn btn-primary" href="#/new">New booking</a></div></div>' +
      '<div class="inline" style="justify-content:space-between;margin-bottom:1rem"><div class="tabs" role="tablist">' + tabs + '</div><div style="min-width:220px;flex:1;max-width:320px"><label class="sr-only" for="bq">Search bookings</label><input id="bq" type="search" placeholder="Search by name, code or room" value="' + esc(App.bookingQuery || '') + '"></div></div>' +
      '<div class="stack">' + (list.length ? list.map(function (b) { return App.bookingCard(b, true); }).join('')
        : '<div class="card">' + App.emptyState('list', all.length ? 'No bookings match' : 'No bookings yet', all.length ? 'Try another tab or clear the search.' : 'Bookings made by guests or at the desk will appear here.', all.length ? '' : '<a class="btn btn-primary" href="#/new">Create the first booking</a>') + '</div>') + '</div>';
    root.onclick = function (e) {
      var t = e.target.closest('[data-f]');
      if (t) { bookingFilter = t.dataset.f; App.refresh(); }
    };
    App.bindBookingActions(root, true);
    var qi = App.$('#bq', root), tm;
    qi.addEventListener('input', function () { clearTimeout(tm); tm = setTimeout(function () { App.bookingQuery = qi.value; App.refresh(); var n = App.$('#bq'); n.focus(); n.setSelectionRange(n.value.length, n.value.length); }, 250); });
    App.$('#csv', root).addEventListener('click', function () {
      App.download('bookings-' + today + '.csv', App.api('exportCsv'), 'text/csv'); App.toast('Bookings exported.', 'success');
    });
  };

  /* ------------------------------------------------------------ rooms and room types */
  V.rooms = function (root) {
    var types = App.api('listTypes'), rooms = App.api('listRooms');
    var typeRows = types.map(function (t) {
      return '<tr><td><strong>' + esc(t.name) + '</strong><br><span class="muted small">' + esc(t.amenities.join(', ')) + '</span></td><td class="num">' + esc(App.money(t.basePrice)) + '</td><td>' + t.capacity + '</td><td>' + t.roomCount + '</td>' +
        '<td class="right"><button class="btn btn-sm" data-edit-type="' + t.id + '">Edit</button> <button class="btn btn-sm btn-ghost" data-del-type="' + t.id + '">Delete</button></td></tr>';
    }).join('');
    var roomRows = rooms.map(function (r) {
      return '<tr><td><strong>' + esc(r.number) + '</strong></td><td>' + esc(r.typeName) + '</td><td>' + r.floor + (r.accessible ? ' &middot; accessible' : '') + '</td><td><span class="pill pill-' + r.status + '">' + (r.status === 'ACTIVE' ? 'Active' : 'Maintenance') + '</span></td>' +
        '<td class="right"><button class="btn btn-sm" data-toggle-room="' + r.id + '" data-status="' + r.status + '">' + (r.status === 'ACTIVE' ? 'Block for maintenance' : 'Reopen') + '</button> <button class="btn btn-sm" data-edit-room="' + r.id + '">Edit</button> <button class="btn btn-sm btn-ghost" data-del-room="' + r.id + '">Delete</button></td></tr>';
    }).join('');
    var isAdmin = App.isAdmin();
    root.innerHTML = '<div class="page-head"><div><h1>Rooms</h1><p>Room types set the base price. Each room belongs to one type.' + (isAdmin ? '' : ' Only the admin can add or edit rooms.') + '</p></div></div>' +
      '<section class="card"><div class="card-head"><h2>Room types</h2>' + (isAdmin ? '<button class="btn btn-primary btn-sm" id="add-type">Add room type</button>' : '') + '</div>' +
      (types.length ? '<div class="table-wrap"><table><thead><tr><th>Type</th><th>Base price per night</th><th>Sleeps</th><th>Rooms</th><th></th></tr></thead><tbody>' + typeRows + '</tbody></table></div>'
        : App.emptyState('bed', 'No room types yet', 'Start with a type such as Standard, Deluxe or Suite, then add rooms to it.', isAdmin ? '<button class="btn btn-primary" id="add-type2">Add your first room type</button>' : '')) + '</section>' +
      '<section class="card"><div class="card-head"><h2>Rooms</h2>' + (isAdmin ? '<button class="btn btn-primary btn-sm" id="add-room"' + (types.length ? '' : ' disabled') + '>Add room</button>' : '') + '</div>' +
      (rooms.length ? '<div class="table-wrap"><table><thead><tr><th>Room</th><th>Type</th><th>Floor</th><th>Status</th><th></th></tr></thead><tbody>' + roomRows + '</tbody></table></div>'
        : App.emptyState('bed', 'No rooms yet', types.length ? 'Add rooms so guests can book them.' : 'Add a room type first.')) + '</section>';
    if (!isAdmin) { App.$$('[data-edit-type],[data-del-type],[data-edit-room],[data-del-room]', root).forEach(function (b) { b.hidden = true; }); }
    var at = App.$('#add-type', root) || App.$('#add-type2', root);
    App.$$('#add-type, #add-type2', root).forEach(function (b) { b.addEventListener('click', function () { typeModal(null); }); });
    var ar = App.$('#add-room', root);
    if (ar) { ar.addEventListener('click', function () { roomModal(null, types); }); }
    if (at) { /* bound above */ }
    root.onclick = function (e) {
      var b;
      if ((b = e.target.closest('[data-edit-type]'))) { typeModal(types.filter(function (t) { return t.id === +b.dataset.editType; })[0]); }
      else if ((b = e.target.closest('[data-edit-room]'))) { roomModal(rooms.filter(function (r) { return r.id === +b.dataset.editRoom; })[0], types); }
      else if ((b = e.target.closest('[data-del-type]'))) { del('deleteType', +b.dataset.delType, 'room type'); }
      else if ((b = e.target.closest('[data-del-room]'))) { del('deleteRoom', +b.dataset.delRoom, 'room'); }
      else if ((b = e.target.closest('[data-toggle-room]'))) {
        try {
          var next = b.dataset.status === 'ACTIVE' ? 'MAINTENANCE' : 'ACTIVE';
          App.api('setRoomStatus', { id: +b.dataset.toggleRoom, status: next });
          App.toast(next === 'ACTIVE' ? 'Room reopened for bookings.' : 'Room blocked for maintenance.', next === 'ACTIVE' ? 'success' : 'warning');
          App.refresh();
        } catch (er) { App.fail(er); }
      }
    };
    function del(method, id, what) {
      App.confirm({ title: 'Delete this ' + what + '?', body: 'This cannot be undone.', ok: 'Delete', danger: true }).then(function (yes) {
        if (!yes) { return; }
        try { App.api(method, { id: id }); App.toast('Deleted.', 'info'); App.refresh(); } catch (er) { App.fail(er); }
      });
    }
  };

  function typeModal(t) {
    App.modal({
      title: t ? 'Edit room type' : 'Add room type',
      body: '<div class="field"><label for="t-n">Name</label><input id="t-n" maxlength="40" value="' + esc(t ? t.name : '') + '" placeholder="Deluxe"></div>' +
        '<div class="row"><div class="field"><label for="t-p">Base price per night (' + esc(App.currency) + ')</label><input id="t-p" type="number" min="1" step="0.01" inputmode="decimal" value="' + (t ? t.basePrice / 100 : '') + '"><span class="hint">Weekend and demand pricing is added on top.</span></div>' +
        '<div class="field"><label for="t-c">Sleeps</label><input id="t-c" type="number" min="1" max="10" value="' + (t ? t.capacity : 2) + '"></div></div>' +
        '<div class="field"><label for="t-d">Description</label><textarea id="t-d" maxlength="240">' + esc(t ? t.description : '') + '</textarea></div>' +
        '<div class="field"><label for="t-a">Amenities</label><input id="t-a" value="' + esc(t ? t.amenities.join(', ') : '') + '" placeholder="WiFi, AC, Breakfast"><span class="hint">Separate with commas.</span></div><div class="form-error" id="t-err" hidden></div>',
      actions: [{ label: 'Cancel', cls: 'btn-ghost' }, {
        label: 'Save room type', cls: 'btn-primary', close: false,
        onClick: function (m) {
          try {
            var price = App.toMinor(App.$('#t-p', m.el).value);
            if (isNaN(price)) { throw new Error('Enter a base price'); }
            App.api('saveType', { id: t ? t.id : 0, name: App.$('#t-n', m.el).value, basePrice: price, capacity: App.$('#t-c', m.el).value, description: App.$('#t-d', m.el).value,
              amenities: App.$('#t-a', m.el).value.split(',') });
            m.close(); App.toast('Room type saved.', 'success'); App.refresh();
          } catch (e) { var err = App.$('#t-err', m.el); err.textContent = e.message; err.hidden = false; App.sound.play('error'); }
        }
      }]
    });
  }

  function roomModal(r, types) {
    var opts = types.map(function (t) { return '<option value="' + t.id + '"' + (r && r.typeId === t.id ? ' selected' : '') + '>' + esc(t.name) + '</option>'; }).join('');
    App.modal({
      title: r ? 'Edit room ' + r.number : 'Add room',
      body: '<div class="row"><div class="field"><label for="r-n">Room number</label><input id="r-n" maxlength="10" value="' + esc(r ? r.number : '') + '" placeholder="101"></div>' +
        '<div class="field"><label for="r-f">Floor</label><input id="r-f" type="number" min="-5" max="100" value="' + (r ? r.floor : 1) + '"></div></div>' +
        '<div class="field"><label for="r-t">Room type</label><select id="r-t">' + opts + '</select></div>' +
        '<label class="check field"><input id="r-a" type="checkbox"' + (r && r.accessible ? ' checked' : '') + '> Accessible room (step-free, wide doorways)</label><div class="form-error" id="r-err" hidden></div>',
      actions: [{ label: 'Cancel', cls: 'btn-ghost' }, {
        label: 'Save room', cls: 'btn-primary', close: false,
        onClick: function (m) {
          try {
            App.api('saveRoom', { id: r ? r.id : 0, number: App.$('#r-n', m.el).value, typeId: +App.$('#r-t', m.el).value, floor: App.$('#r-f', m.el).value, accessible: App.$('#r-a', m.el).checked });
            m.close(); App.toast('Room saved.', 'success'); App.refresh();
          } catch (e) { var err = App.$('#r-err', m.el); err.textContent = e.message; err.hidden = false; App.sound.play('error'); }
        }
      }]
    });
  }

  /* ------------------------------------------------------------ guests */
  V.guests = function (root) {
    var guests = App.api('listGuests');
    root.innerHTML = '<div class="page-head"><div><h1>Guests</h1><p>Everyone who has an account or was booked at the desk. Walk-in guests can claim their record later by registering with the same email.</p></div><button class="btn btn-primary" id="add-guest">Add guest</button></div>' +
      '<div class="card">' + (guests.length ? '<div class="table-wrap"><table><thead><tr><th>Name</th><th>Email</th><th>Phone</th><th>Bookings</th><th>Account</th></tr></thead><tbody>' + guests.map(function (g) {
        return '<tr><td><strong>' + esc(g.name) + '</strong></td><td>' + esc(g.email) + '</td><td>' + esc(g.phone || '-') + '</td><td>' + g.bookings + '</td><td><span class="pill ' + (g.walkIn ? '' : 'pill-ACTIVE') + '">' + (g.walkIn ? 'Desk booking' : 'Registered') + '</span></td></tr>';
      }).join('') + '</tbody></table></div>' : App.emptyState('users', 'No guests yet', 'Guests appear here when they register or when you book for them.')) + '</div>';
    App.$('#add-guest', root).addEventListener('click', function () {
      App.modal({
        title: 'Add guest',
        body: '<div class="field"><label for="g-n">Full name</label><input id="g-n" maxlength="60"></div><div class="field"><label for="g-e">Email</label><input id="g-e" type="email" maxlength="80"></div><div class="field"><label for="g-p">Phone (optional)</label><input id="g-p" type="tel" maxlength="20"></div><div class="form-error" id="g-err" hidden></div>',
        actions: [{ label: 'Cancel', cls: 'btn-ghost' }, {
          label: 'Add guest', cls: 'btn-primary', close: false,
          onClick: function (m) {
            try { App.api('createGuest', { name: App.$('#g-n', m.el).value, email: App.$('#g-e', m.el).value, phone: App.$('#g-p', m.el).value }); m.close(); App.toast('Guest added.', 'success'); App.refresh(); }
            catch (e) { var err = App.$('#g-err', m.el); err.textContent = e.message; err.hidden = false; }
          }
        }]
      });
    });
  };

  /* ------------------------------------------------------------ waitlist */
  V.waitlist = function (root) {
    var list = App.api('allWaitlist');
    root.innerHTML = '<div class="page-head"><div><h1>Waitlist</h1><p>Guests waiting for sold-out dates. When a room frees up, the oldest request is booked automatically.</p></div></div><div class="card">' +
      (list.length ? '<div class="table-wrap"><table><thead><tr><th>Guest</th><th>Room type</th><th>Dates</th><th>Guests</th><th>Status</th><th></th></tr></thead><tbody>' + list.map(function (w) {
        return '<tr><td><strong>' + esc(w.guestName) + '</strong></td><td>' + esc(w.typeName) + '</td><td>' + esc(App.fmtShort(w.checkIn)) + ' to ' + esc(App.fmtShort(w.checkOut)) + '</td><td>' + w.guests + '</td><td><span class="pill pill-' + w.status + '">' + w.status.toLowerCase() + '</span></td>' +
          '<td class="right">' + (w.status === 'WAITING' ? '<button class="btn btn-sm btn-ghost" data-rm="' + w.id + '">Remove</button>' : '') + '</td></tr>';
      }).join('') + '</tbody></table></div>' : App.emptyState('list', 'Nobody is waiting', 'When a guest searches a fully booked date they can join the waitlist, and they show up here.')) + '</div>';
    root.onclick = function (e) {
      var b = e.target.closest('[data-rm]');
      if (!b) { return; }
      try { App.api('cancelWaitlist', { id: +b.dataset.rm }); App.toast('Removed from the waitlist.', 'info'); App.refresh(); } catch (er) { App.fail(er); }
    };
  };

  /* ------------------------------------------------------------ settings (admin) */
  V.settings = function (root) {
    var s = App.api('getSettings');
    var staff = App.api('listStaff');
    function num(id, label, val, min, max, hint) {
      return '<div class="field"><label for="' + id + '">' + label + '</label><input id="' + id + '" type="number" min="' + min + '" max="' + max + '" value="' + val + '">' + (hint ? '<span class="hint">' + hint + '</span>' : '') + '</div>';
    }
    root.innerHTML = '<div class="page-head"><div><h1>Settings</h1><p>Pricing rules, refund policy and staff accounts. Every price a guest sees is explained with these rules.</p></div></div>' +
      '<form id="sf" class="stack" novalidate><section class="card"><div class="card-head"><h2>Hotel</h2></div><div class="row">' +
      '<div class="field"><label for="st-name">Hotel name</label><input id="st-name" maxlength="60" value="' + esc(s.hotelName) + '"></div>' +
      '<div class="field"><label for="st-cur">Currency symbol</label><input id="st-cur" maxlength="4" value="' + esc(s.currency) + '"></div>' +
      num('st-tax', 'Tax (%)', s.taxPercent, 0, 50) + num('st-max', 'Longest stay (nights)', s.maxStayNights, 1, 90) + '</div>' +
      '<div class="row"><div class="field"><label for="st-ci">Check-in time</label><input id="st-ci" type="time" value="' + esc(s.checkInTime) + '"></div><div class="field"><label for="st-co">Check-out time</label><input id="st-co" type="time" value="' + esc(s.checkOutTime) + '"></div></div></section>' +
      '<section class="card"><div class="card-head"><h2>Dynamic pricing</h2></div><div class="row">' +
      num('st-wk', 'Weekend uplift (%)', s.weekendPercent, 0, 100, 'Added to Friday and Saturday nights') +
      num('st-hd', 'High-demand uplift (%)', s.highDemandPercent, 0, 100, 'Added to nights that are nearly full') +
      num('st-ht', 'High demand starts at (% full)', s.highDemandThreshold, 1, 100) +
      num('st-eb', 'Early-booking discount (%)', s.earlyBirdPercent, 0, 50) +
      num('st-ed', 'Early-booking starts (days ahead)', s.earlyBirdDays, 1, 365) +
      num('st-gd', 'Gap-night discount (%)', s.gapDiscountPercent, 0, 80, 'For stays that exactly fill a short free window') +
      num('st-gn', 'Longest gap offered (nights)', s.gapMaxNights, 1, 7) + '</div></section>' +
      '<section class="card"><div class="card-head"><h2>Cancellation refunds</h2></div><div class="row">' +
      num('st-rf', 'Full refund until (days before arrival)', s.refundFullDays, 0, 90) + num('st-rh', '50% refund until (days before arrival)', s.refundHalfDays, 0, 90, 'After this, no refund') + '</div></section>' +
      '<div class="form-error" id="st-err" hidden></div><div><button class="btn btn-primary" type="submit">Save settings</button></div></form>' +
      '<section class="card" style="margin-top:1rem"><div class="card-head"><h2>Staff accounts</h2><button class="btn btn-sm btn-primary" id="add-staff">Add receptionist</button></div><div class="table-wrap"><table><thead><tr><th>Name</th><th>Email</th><th>Role</th></tr></thead><tbody>' +
      staff.map(function (u) { return '<tr><td><strong>' + esc(u.name) + '</strong></td><td>' + esc(u.email) + '</td><td><span class="role-tag">' + esc(u.role.toLowerCase()) + '</span></td></tr>'; }).join('') + '</tbody></table></div></section>' +
      '<section class="card" style="margin-top:1rem"><div class="card-head"><h2>Your data</h2></div><p class="muted">Everything is stored in this browser only. Clearing it removes all rooms, guests and bookings and returns you to first-time setup.</p><button class="btn btn-danger" id="reset">Delete all data</button></section>';
    function val(id) { return App.$('#' + id, root).value; }
    App.$('#sf', root).addEventListener('submit', function (e) {
      e.preventDefault();
      var err = App.$('#st-err', root); err.hidden = true;
      try {
        App.api('updateSettings', { hotelName: val('st-name'), currency: val('st-cur'), taxPercent: val('st-tax'), maxStayNights: val('st-max'), checkInTime: val('st-ci'), checkOutTime: val('st-co'),
          weekendPercent: val('st-wk'), highDemandPercent: val('st-hd'), highDemandThreshold: val('st-ht'), earlyBirdPercent: val('st-eb'), earlyBirdDays: val('st-ed'),
          gapDiscountPercent: val('st-gd'), gapMaxNights: val('st-gn'), refundFullDays: val('st-rf'), refundHalfDays: val('st-rh') });
        App.currency = val('st-cur'); App.hotelName = val('st-name');
        App.toast('Settings saved. New prices apply to new bookings.', 'success'); App.renderShell();
      } catch (ex) { err.textContent = ex.message; err.hidden = false; App.sound.play('error'); }
    });
    App.$('#add-staff', root).addEventListener('click', function () {
      App.modal({
        title: 'Add receptionist',
        body: '<div class="field"><label for="u-n">Full name</label><input id="u-n" maxlength="60"></div><div class="field"><label for="u-e">Email</label><input id="u-e" type="email"></div><div class="field"><label for="u-p">Password</label><input id="u-p" type="password" autocomplete="new-password"><span class="hint">At least 6 characters.</span></div><div class="form-error" id="u-err" hidden></div>',
        actions: [{ label: 'Cancel', cls: 'btn-ghost' }, {
          label: 'Create account', cls: 'btn-primary', close: false,
          onClick: function (m) {
            try { App.api('createStaff', { name: App.$('#u-n', m.el).value, email: App.$('#u-e', m.el).value, password: App.$('#u-p', m.el).value }); m.close(); App.toast('Receptionist added.', 'success'); App.refresh(); }
            catch (ex) { var er = App.$('#u-err', m.el); er.textContent = ex.message; er.hidden = false; }
          }
        }]
      });
    });
    App.$('#reset', root).addEventListener('click', function () {
      App.confirm({ title: 'Delete all data?', body: 'All rooms, guests, bookings and accounts in this browser will be removed. This cannot be undone.', ok: 'Delete everything', danger: true }).then(function (yes) {
        if (!yes) { return; }
        App.api('resetAll'); App.clearAll(); App.setUser(null); App.toast('All data deleted.', 'info'); App.boot(true);
      });
    });
  };
})();
