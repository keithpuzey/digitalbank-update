/* Admin dashboard: Audit activity line chart, transaction volume chart and shared date range. Chart.js 2.x. */
(function () {
	'use strict';
	var card = document.getElementById('audit-activity-card');
	if (!card || typeof Chart === 'undefined') return;

	var COLORS = ['#2f6fed', '#f08a24', '#1a9e8f', '#8a5cf5', '#d6457a', '#7a8699'];
	var urls = { audit: card.dataset.auditUrl, activity: card.dataset.activityUrl, volume: card.dataset.volumeUrl };
	var fx = window.dbMoney || { symbol: '$', convert: function (v) { return Number(v); } };
	var $ = function (id) { return document.getElementById(id); };

	var state = { range: '7d', from: '', to: '', hourly: false, fromHour: 0, toHour: 23, group: 'event', field: 'channel', mode: 'exclude',
		values: { event: [], channel: ['SYSTEM'], location: [] } };
	var report = null, auditChart = null, volumeChart = null, timer = null, seq = 0;

	function el(tag, cls, text) {
		var n = document.createElement(tag);
		if (cls) n.className = cls;
		if (text !== undefined) n.textContent = text;
		return n;
	}
	function setActive(groupId, attr, val) {
		var btns = $(groupId).querySelectorAll('button');
		for (var i = 0; i < btns.length; i++) {
			var on = btns[i].getAttribute(attr) === val;
			btns[i].classList.toggle('active', on);
			btns[i].setAttribute('aria-pressed', on ? 'true' : 'false');
		}
	}
	function hh(h) { return ('0' + (h % 24)).slice(-2) + ':00'; }
	function fmt(n) { return Number(n || 0).toLocaleString(); }
	function color(i, key) { return key === '__OTHER__' ? COLORS[5] : COLORS[i % 5]; }

	/* Custom ranges of up to 3 days can be shown hour by hour. */
	function canHourly() {
		if (state.range !== 'custom' || !state.from || !state.to) return false;
		var d = (new Date(state.to + 'T00:00:00') - new Date(state.from + 'T00:00:00')) / 864e5;
		return d >= 0 && d < 3;
	}
	function hourlyOn() { return state.range === 'today' || (state.hourly && canHourly()); }

	function syncHourControls() {
		var hb = $('aa-hourly'), ok = canHourly();
		hb.disabled = !ok;
		hb.title = ok ? 'Show hour by hour' : 'Hourly view needs a range of 3 days or less';
		var on = hourlyOn() && state.range === 'custom';
		hb.classList.toggle('active', on); hb.setAttribute('aria-pressed', on ? 'true' : 'false');
		$('aa-hours').style.display = hourlyOn() ? '' : 'none';
		$('aa-from-hour').value = state.fromHour; $('aa-to-hour').value = state.toHour;
	}

	function query() {
		var q = 'range=' + encodeURIComponent(state.range);
		if (state.range === 'custom') {
			if (state.from) q += '&from=' + encodeURIComponent(state.from);
			if (state.to) q += '&to=' + encodeURIComponent(state.to);
		}
		if (hourlyOn()) {
			q += '&hourly=true&fromHour=' + state.fromHour + '&toHour=' + state.toHour;
		}
		return q;
	}

	/* Sparkline on the Sign-ins tile */
	(function spark() {
		var svg = $('stat-logins-spark');
		if (!svg) return;
		var data = (svg.getAttribute('data-spark') || '').split(',').map(Number).filter(function (n) { return !isNaN(n); });
		if (data.length < 2) return;
		var max = Math.max.apply(null, data) || 1, w = 120, h = 28, pts = [];
		for (var i = 0; i < data.length; i++) {
			pts.push((i * w / (data.length - 1)).toFixed(1) + ',' + (h - 2 - (data[i] / max) * (h - 4)).toFixed(1));
		}
		svg.querySelector('polyline').setAttribute('points', pts.join(' '));
	})();

	/* ---------- Audit activity ---------- */
	function loadAudit() {
		var my = ++seq;
		var q = query() + '&groupBy=' + state.group + '&filterField=' + state.field + '&mode=' + state.mode +
			'&values=' + encodeURIComponent(state.values[state.field].join(','));
		return fetch(urls.activity + '?' + q, { credentials: 'same-origin', headers: { 'Accept': 'application/json' } })
			.then(function (r) { if (!r.ok) throw new Error(r.status); return r.json(); })
			.then(function (rep) { if (my !== seq) return; report = rep; syncHourControls(); renderAudit(); stamp(); })
			.catch(function () { $('aa-empty-text').textContent = 'Could not load audit activity.'; $('aa-empty').style.display = ''; });
	}

	function renderAudit() {
		var rep = report;
		$('aa-kpi-total').textContent = fmt(rep.total);
		$('aa-kpi-total-sub').textContent = rangeText();
		$('aa-kpi-failed').textContent = fmt(rep.failed);
		$('aa-kpi-failed-sub').textContent = rep.total ? (100 * rep.failed / rep.total).toFixed(1) + '% of events' : '';
		$('aa-kpi-channel').textContent = rep.topChannel ? rep.topChannel.label : '–';
		$('aa-kpi-channel-sub').textContent = rep.topChannel ? fmt(rep.topChannel.count) + ' events' : '';
		$('aa-kpi-location').textContent = rep.topLocation ? rep.topLocation.label : '–';
		$('aa-kpi-location-sub').textContent = rep.topLocation ? fmt(rep.topLocation.count) + ' events' : '';

		renderChips();
		renderSummary();

		var names = { event: 'event type', channel: 'channel', location: 'location' };
		$('aa-breakdown-title').textContent = 'Events by ' + names[state.group];

		var empty = !rep.series.length || !rep.total;
		$('aa-empty').style.display = empty ? '' : 'none';
		if (empty) $('aa-empty-text').textContent = 'No audit events for these filters.';

		var datasets = rep.series.map(function (s, i) {
			var c = color(i, s.key);
			return { label: s.label, data: s.data, borderColor: c, backgroundColor: c, fill: false, lineTension: 0.25,
				borderWidth: 2, pointRadius: rep.labels.length > 31 ? 2 : 3, pointHoverRadius: 5, _key: s.key };
		});
		if (auditChart) auditChart.destroy();
		auditChart = new Chart($('aa-chart'), {
			type: 'line',
			data: { labels: rep.labels, datasets: datasets },
			options: {
				maintainAspectRatio: false,
				legend: { position: 'bottom' },
				tooltips: { mode: 'index', intersect: false },
				hover: { mode: 'nearest', intersect: true },
				scales: { yAxes: [{ ticks: { beginAtZero: true, precision: 0 } }],
				          xAxes: [{ gridLines: { display: false }, ticks: { autoSkip: true, maxTicksLimit: 12 } }] },
				onClick: function (evt, elements) {
					if (!elements || !elements.length) return;
					var ds = datasets[elements[0]._datasetIndex];
					if (ds) openAudit(state.group, ds._key, elements[0]._index);
				}
			}
		});

		var list = $('aa-breakdown');
		while (list.firstChild) list.removeChild(list.firstChild);
		var max = rep.series.reduce(function (m, s) { return Math.max(m, s.total); }, 0) || 1;
		rep.series.forEach(function (s, i) {
			var b = el('button', 'aa-row');
			b.type = 'button';
			b.id = 'aa-breakdown-' + String(s.key).toLowerCase().replace(/[^a-z0-9]+/g, '-');
			var top = el('span', 'aa-row-top');
			var lab = el('span', 'aa-row-label');
			var dot = el('span', 'aa-dot'); dot.style.background = color(i, s.key);
			lab.appendChild(dot); lab.appendChild(el('span', '', s.label));
			var pct = rep.total ? (100 * s.total / rep.total).toFixed(1) : '0.0';
			top.appendChild(lab); top.appendChild(el('span', 'aa-row-count', fmt(s.total) + ' · ' + pct + '%'));
			var bar = el('span', 'aa-bar'), fill = el('span');
			fill.style.width = (100 * s.total / max) + '%'; fill.style.background = color(i, s.key);
			bar.appendChild(fill);
			b.appendChild(top); b.appendChild(bar);
			b.addEventListener('click', function () { openAudit(state.group, s.key); });
			list.appendChild(b);
		});
	}

	function renderChips() {
		var box = $('aa-chips');
		while (box.firstChild) box.removeChild(box.firstChild);
		var sel = state.values[state.field];
		var opts = (report.options || []).slice();
		sel.forEach(function (v) { if (!opts.some(function (o) { return o.key === v; })) opts.push({ key: v, label: v }); });
		opts.forEach(function (o) {
			var on = sel.indexOf(o.key) >= 0;
			var b = el('button', 'aa-chip' + (on ? ' on-' + state.mode : ''), o.label);
			b.type = 'button';
			b.id = 'aa-chip-' + String(o.key).toLowerCase().replace(/[^a-z0-9]+/g, '-');
			b.setAttribute('aria-pressed', on ? 'true' : 'false');
			b.addEventListener('click', function () {
				var i = sel.indexOf(o.key);
				if (i >= 0) sel.splice(i, 1); else sel.push(o.key);
				loadAudit();
			});
			box.appendChild(b);
		});
	}

	function renderSummary() {
		var sel = state.values[state.field], names = { event: 'events', channel: 'channels', location: 'locations' };
		$('aa-summary').textContent = sel.length
			? (state.mode === 'include' ? 'Showing only ' : 'Hiding ') + sel.length + ' ' + names[state.field] + ' (' + sel.join(', ') + ')'
			: 'No filter applied';
	}

	function rangeText() {
		if (state.range === 'today') return state.fromHour > 0 || state.toHour < 23 ? 'Today, ' + hh(state.fromHour) + ' to ' + hh(state.toHour + 1) : 'Today';
		if (state.range === '7d') return 'Last 7 days';
		if (state.range === '30d') return 'Last 30 days';
		var hrs = report && report.hourly ? ' (hourly' + (state.fromHour > 0 || state.toHour < 23 ? ', ' + hh(state.fromHour) + ' to ' + hh(state.toHour + 1) : '') + ')' : '';
		return (report && report.from ? report.from + ' to ' + report.to : 'Custom range') + hrs;
	}

	function openAudit(dim, key, bucket) {
		var p = [];
		var param = dim === 'event' ? 'action' : dim;
		var specific = dim !== 'all' && key !== '__OTHER__';
		if (specific) p.push(param + '=' + encodeURIComponent(key));
		var sel = state.values[state.field];
		if (sel.length) {
			var fp = state.field === 'event' ? 'action' : state.field;
			if (state.mode === 'exclude') fp = 'exclude_' + fp;
			if (!(specific && fp === param)) p.push(fp + '=' + encodeURIComponent(sel.join(',')));
		}
		if (report && report.hourly && report.starts.length) {
			/* a clicked point opens exactly that hour; otherwise the whole hourly window */
			var i = bucket === undefined ? -1 : bucket;
			var from = i >= 0 && report.starts[i] ? report.starts[i] : report.starts[0];
			var until = i >= 0 && report.ends[i] ? report.ends[i] : report.ends[report.ends.length - 1];
			p.push('from_time=' + encodeURIComponent(from)); p.push('until_time=' + encodeURIComponent(until));
		} else if (report && report.from) { p.push('from=' + report.from); p.push('to=' + report.to); }
		window.location.href = urls.audit + (p.length ? '?' + p.join('&') : '');
	}

	/* ---------- Transaction volume ---------- */
	function loadVolume() {
		return fetch(urls.volume + '?' + query(), { credentials: 'same-origin', headers: { 'Accept': 'application/json' } })
			.then(function (r) { if (!r.ok) throw new Error(r.status); return r.json(); })
			.then(function (v) {
				var title = { today: 'today (hourly)', '7d': 'last 7 days', '30d': 'last 30 days' }[state.range] || (v.from + ' to ' + v.to);
				$('volume-title').textContent = 'Transaction volume, ' + title;
				var credits = (v.credits || []).map(function (x) { return fx.convert(x); });
				var debits = (v.debits || []).map(function (x) { return fx.convert(x); });
				if (volumeChart) volumeChart.destroy();
				volumeChart = new Chart($('volumeChart'), {
					type: 'bar',
					data: { labels: v.labels, datasets: [
						{ label: 'Credits', data: credits, backgroundColor: 'rgba(18,181,166,.75)' },
						{ label: 'Debits', data: debits, backgroundColor: 'rgba(20,99,255,.75)' }] },
					options: { maintainAspectRatio: false, legend: { position: 'bottom' },
						scales: { yAxes: [{ ticks: { beginAtZero: true, callback: function (x) { return fx.symbol + x.toLocaleString(); } } }],
						          xAxes: [{ gridLines: { display: false }, ticks: { autoSkip: true, maxTicksLimit: 16 } }] } }
				});
			}).catch(function () { /* leave previous chart */ });
	}

	function stamp() {
		var d = new Date(), pad = function (n) { return (n < 10 ? '0' : '') + n; };
		$('aa-updated').textContent = 'Updated ' + pad(d.getHours()) + ':' + pad(d.getMinutes());
	}
	function refresh() { return Promise.all([loadAudit(), loadVolume()]); }

	/* ---------- Controls ---------- */
	$('aa-range').addEventListener('click', function (e) {
		var b = e.target.closest('button[data-range]'); if (!b) return;
		state.range = b.getAttribute('data-range');
		setActive('aa-range', 'data-range', state.range);
		$('aa-custom').style.display = state.range === 'custom' ? '' : 'none';
		if (state.range === 'custom') {
			var t = new Date(), iso = function (d) { return d.getFullYear() + '-' + ('0' + (d.getMonth() + 1)).slice(-2) + '-' + ('0' + d.getDate()).slice(-2); };
			if (!$('aa-to').value) $('aa-to').value = iso(t);
			if (!$('aa-from').value) { var f = new Date(t.getTime() - 6 * 864e5); $('aa-from').value = iso(f); }
			state.from = $('aa-from').value; state.to = $('aa-to').value;
		}
		if (state.range !== 'custom') state.hourly = false;
		syncHourControls();
		refresh();
	});
	['aa-from', 'aa-to'].forEach(function (id) {
		$(id).addEventListener('change', function () {
			state.from = $('aa-from').value; state.to = $('aa-to').value;
			if (state.range === 'custom' && state.from && state.to) { syncHourControls(); refresh(); }
		});
	});
	$('aa-hourly').addEventListener('click', function () {
		if (!canHourly()) return;
		state.hourly = !state.hourly;
		if (!state.hourly) { state.fromHour = 0; state.toHour = 23; }
		syncHourControls(); refresh();
	});
	['aa-from-hour', 'aa-to-hour'].forEach(function (id) {
		$(id).addEventListener('change', function () {
			var f = parseInt($('aa-from-hour').value, 10), t = parseInt($('aa-to-hour').value, 10);
			if (t < f) { if (id === 'aa-from-hour') t = f; else f = t; }
			state.fromHour = f; state.toHour = t; syncHourControls(); refresh();
		});
	});
	$('aa-group').addEventListener('click', function (e) {
		var b = e.target.closest('button[data-group]'); if (!b) return;
		state.group = b.getAttribute('data-group'); setActive('aa-group', 'data-group', state.group); loadAudit();
	});
	$('aa-mode').addEventListener('click', function (e) {
		var b = e.target.closest('button[data-mode]'); if (!b) return;
		state.mode = b.getAttribute('data-mode'); setActive('aa-mode', 'data-mode', state.mode); loadAudit();
	});
	$('aa-field').addEventListener('click', function (e) {
		var b = e.target.closest('button[data-field]'); if (!b) return;
		state.field = b.getAttribute('data-field'); setActive('aa-field', 'data-field', state.field); loadAudit();
	});
	$('aa-clear').addEventListener('click', function () { state.values[state.field] = []; loadAudit(); });
	$('aa-refresh').addEventListener('click', refresh);
	$('aa-live').addEventListener('click', function () {
		var on = !timer;
		if (on) timer = setInterval(refresh, 30000); else { clearInterval(timer); timer = null; }
		this.textContent = 'Auto-refresh: ' + (on ? 'on (30s)' : 'off');
		this.setAttribute('aria-pressed', on ? 'true' : 'false');
		this.classList.toggle('active', on);
	});
	$('aa-open-audit').addEventListener('click', function () { openAudit('all', ''); });
	$('aa-export').addEventListener('click', function () {
		if (!report) return;
		var q = function (s) { s = String(s); return /^[=+\-@]/.test(s) ? "'" + s : s; };
		var esc = function (s) { return '"' + q(s).replace(/"/g, '""') + '"'; };
		var rows = [['Period'].concat(report.series.map(function (s) { return esc(s.label); })).join(',')];
		report.labels.forEach(function (l, i) {
			rows.push([esc(l)].concat(report.series.map(function (s) { return s.data[i]; })).join(','));
		});
		var blob = new Blob([rows.join('\n')], { type: 'text/csv;charset=utf-8' });
		var a = document.createElement('a');
		a.href = URL.createObjectURL(blob); a.download = 'audit-activity.csv';
		document.body.appendChild(a); a.click(); document.body.removeChild(a);
		setTimeout(function () { URL.revokeObjectURL(a.href); }, 1000);
	});
	var explore = $('stat-logins-explore');
	if (explore) explore.addEventListener('click', function () {
		state.range = 'today'; state.hourly = false; state.fromHour = 0; state.toHour = 23;
		setActive('aa-range', 'data-range', 'today'); $('aa-custom').style.display = 'none'; syncHourControls();
		state.group = 'channel'; setActive('aa-group', 'data-group', 'channel');
		state.field = 'event'; setActive('aa-field', 'data-field', 'event');
		state.mode = 'include'; setActive('aa-mode', 'data-mode', 'include');
		state.values.event = ['LOGIN_SUCCESS', 'LOGIN_FAILURE'];
		refresh().then(function () { card.scrollIntoView({ behavior: 'smooth', block: 'start' }); });
	});

	syncHourControls();
	refresh();
})();
