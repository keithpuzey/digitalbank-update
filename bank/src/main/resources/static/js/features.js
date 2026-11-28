document.addEventListener('DOMContentLoaded', function () {

  // Includes rows on other DataTables pages, which are detached from the document.
  function findAll(selector) {
    var found = new Set(document.querySelectorAll(selector));
    if (window.jQuery && jQuery.fn.dataTable) {
      jQuery.fn.dataTable.tables().forEach(function (table) {
        jQuery(table).DataTable().rows().nodes().to$().find(selector).each(function () {
          found.add(this);
        });
      });
    }
    return Array.from(found);
  }

  function slotSelector(key) {
    return '.feature-badge-slot[data-feature="' + key + '"]';
  }

  function expireBadge(badge, remainingMs) {
    setTimeout(function () { badge.remove(); }, remainingMs);
  }

  function showBadges(key, durationMs, serverTimeMs) {
    findAll(slotSelector(key)).forEach(function (slot) {
      if (slot.querySelector('.new-badge')) return;
      var eventMs = parseInt(slot.dataset.eventMs, 10);
      if (isNaN(eventMs)) return;
      var remaining = durationMs - (serverTimeMs - eventMs);
      if (remaining <= 0) return;
      var badge = document.createElement('span');
      badge.className = 'new-badge';
      badge.dataset.remainingMs = remaining;
      slot.appendChild(badge);
      expireBadge(badge, remaining);
    });
  }

  function hideBadges(key) {
    findAll(slotSelector(key) + ' .new-badge').forEach(function (b) { b.remove(); });
  }

  document.querySelectorAll('.feature-toggle').forEach(function (link) {
    link.addEventListener('click', function (e) {
      e.preventDefault();
      e.stopPropagation();                       // keep the dropdown open

      fetch(link.dataset.url, { method: 'POST', credentials: 'same-origin' })
        .then(function (r) {
          if (!r.ok) throw new Error('HTTP ' + r.status);
          return r.json();
        })
        .then(function (res) {
          var icon = link.querySelector('.feature-state');
          icon.classList.toggle('fa-check-square-o', res.enabled);
          icon.classList.toggle('fa-square-o', !res.enabled);
          link.style.fontWeight = res.enabled ? '600' : 'normal';
          if (res.enabled) {
            showBadges(res.key, res.durationMs, res.serverTimeMs);
          } else {
            hideBadges(res.key);
          }
        })
        .catch(function (err) {
          console.error('Feature toggle failed:', err);
          alert('Could not toggle feature (' + err.message + ')');
        });
    });
  });

  // Wait for page scripts (e.g. DataTables) to initialise before scheduling expiry.
  window.addEventListener('load', function () {
    findAll('.new-badge[data-remaining-ms]').forEach(function (b) {
      expireBadge(b, parseInt(b.dataset.remainingMs, 10));
    });
  });
});
