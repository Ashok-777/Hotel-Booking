/* Charts drawn with plain SVG/CSS (no libraries). Colours come from CSS variables so both themes work. */
(function () {
  'use strict';
  var C = (App.charts = {});

  /** Bars for rooms occupied per day. series: [{date, booked, percent, today}] */
  C.occupancy = function (el, series, activeRooms) {
    var W = 680, H = 210, padL = 30, padB = 34, padT = 12;
    var n = series.length;
    var plotW = W - padL - 6, plotH = H - padB - padT;
    var bw = plotW / n;
    var max = Math.max(activeRooms, 1);
    var svg = '<svg class="chart" viewBox="0 0 ' + W + ' ' + H + '" role="img" aria-label="Rooms occupied per day, from last week to two weeks ahead">';
    [0, 0.5, 1].forEach(function (f) {
      var y = padT + plotH - plotH * f;
      svg += '<line class="axis" x1="' + padL + '" x2="' + (W - 6) + '" y1="' + y + '" y2="' + y + '"/>';
      svg += '<text x="' + (padL - 6) + '" y="' + (y + 4) + '" text-anchor="end">' + Math.round(max * f) + '</text>';
    });
    series.forEach(function (d, i) {
      var h = plotH * (d.booked / max);
      var x = padL + i * bw + bw * 0.16;
      var w = bw * 0.68;
      var y = padT + plotH - h;
      var cls = 'bar' + (d.today ? ' today' : '') + (d.date < App.today() ? ' past' : '');
      svg += '<rect class="' + cls + '" x="' + x.toFixed(1) + '" y="' + y.toFixed(1) + '" width="' + w.toFixed(1) + '" height="' + Math.max(h, d.booked ? 2 : 0).toFixed(1) + '" rx="3" style="animation-delay:' + (i * 18) + 'ms"><title>' + App.esc(App.fmtDate(d.date)) + ': ' + d.booked + ' of ' + activeRooms + ' rooms (' + d.percent + '%)</title></rect>';
      var todayIdx = -1;
      series.forEach(function (x, k) { if (x.today) { todayIdx = k; } });
      if (d.today || (i % 3 === 0 && Math.abs(i - todayIdx) > 1)) {
        svg += '<text x="' + (x + w / 2).toFixed(1) + '" y="' + (H - 16) + '" text-anchor="middle">' + App.esc(App.fmtShort(d.date)) + '</text>';
      }
    });
    svg += '</svg>';
    el.innerHTML = svg + '<div class="legend"><span><i style="background:var(--brand)"></i>Rooms booked</span><span><i style="background:var(--accent)"></i>Today</span></div>';
  };

  /** Horizontal bars. rows: [{label, value, text}] */
  C.hbars = function (el, rows) {
    var max = 0;
    rows.forEach(function (r) { if (r.value > max) { max = r.value; } });
    el.innerHTML = rows.map(function (r, i) {
      var pct = max > 0 ? Math.max(2, Math.round((r.value / max) * 100)) : 0;
      return '<div class="hbar"><span title="' + App.esc(r.label) + '">' + App.esc(r.label) + '</span><div class="track"><div class="fill" style="width:' + pct + '%;animation-delay:' + (i * 80) + 'ms"></div></div><b class="num">' + App.esc(r.text) + '</b></div>';
    }).join('');
  };

  /** Ring gauge showing a percentage. */
  C.ring = function (el, percent, label) {
    el.innerHTML = '<div class="ring" style="--p:0" role="img" aria-label="' + percent + ' percent ' + App.esc(label) + '"><div><span><span class="ring-n">0</span>%<small>' + App.esc(label) + '</small></span></div></div>';
    var ring = el.querySelector('.ring');
    var n = el.querySelector('.ring-n');
    if (App.reducedMotion()) { ring.style.setProperty('--p', percent); n.textContent = percent; return; }
    var start = performance.now();
    (function step(now) {
      var p = Math.min(1, (now - start) / 800);
      var v = percent * (1 - Math.pow(1 - p, 3));
      ring.style.setProperty('--p', v.toFixed(1));
      n.textContent = Math.round(v);
      if (p < 1) { requestAnimationFrame(step); }
    })(start);
  };
})();
