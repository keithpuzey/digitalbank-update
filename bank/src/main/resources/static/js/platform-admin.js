/* Platform console charts (Chart.js 2.4 API). Canvas data-* attributes describe each chart. */
(function () {
  function ctxPath() { var m = document.querySelector('link[href*="/css/"]'); return m ? m.getAttribute('href').split('/css/')[0] : ''; }
  var base = ctxPath();

  function qs(el, extra) {
    var p = [];
    ['metric', 'vertical', 'split', 'range', 'from', 'to', 'hourly'].forEach(function (k) {
      var v = el.getAttribute('data-' + k);
      if (v !== null && v !== '' && v !== 'null') p.push(k + '=' + encodeURIComponent(v));
    });
    return p.join('&');
  }

  function draw(el) {
    var type = el.getAttribute('data-type') || 'line';
    fetch(base + (el.getAttribute('data-endpoint') || '/admin/platform/data/timeseries') + '?' + qs(el), { credentials: 'same-origin' })
      .then(function (r) { return r.json(); })
      .then(function (d) {
        var sets = d.series.map(function (s) {
          return { label: s.name, data: s.data, borderColor: s.color, backgroundColor: type === 'bar' ? s.color : s.color + '22',
                   borderWidth: 2, pointRadius: 2, fill: type !== 'bar' && d.series.length === 1, lineTension: 0.25 };
        });
        new Chart(el.getContext('2d'), {
          type: type,
          data: { labels: d.labels, datasets: sets },
          options: { responsive: true, maintainAspectRatio: false, legend: { display: sets.length > 1, position: 'bottom' },
                     scales: { xAxes: [{ stacked: type === 'bar', gridLines: { display: false } }],
                               yAxes: [{ stacked: type === 'bar', ticks: { beginAtZero: true } }] } }
        });
      });
  }

  function drawStatus(el) {
    var labels = (el.getAttribute('data-labels') || '').split(',').filter(Boolean);
    var values = (el.getAttribute('data-values') || '').split(',').filter(Boolean).map(Number);
    var colors = { '2xx': '#2e9e5b', '3xx': '#3b82f6', '4xx': '#e0a800', '5xx': '#d64545' };
    new Chart(el.getContext('2d'), {
      type: 'doughnut',
      data: { labels: labels, datasets: [{ data: values, backgroundColor: labels.map(function (l) { return colors[l] || '#999'; }) }] },
      options: { responsive: true, maintainAspectRatio: false, legend: { position: 'right' } }
    });
  }

  document.addEventListener('DOMContentLoaded', function () {
    if (typeof Chart === 'undefined') return;
    document.querySelectorAll('canvas[data-metric], canvas[data-endpoint]').forEach(draw);
    var s = document.getElementById('chart-status'); if (s) drawStatus(s);
  });
})();
