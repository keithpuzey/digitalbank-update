/* Header notification bell: "Mark all as read" without leaving the page. */
document.addEventListener('DOMContentLoaded', function () {
  var menu = document.getElementById('notification-menu');
  var markAll = document.getElementById('notification-mark-all');
  if (!menu || !markAll) return;

  markAll.addEventListener('click', function (e) {
    // Keep the dropdown open while the request runs
    e.preventDefault();
    e.stopPropagation();
    markAll.disabled = true;
    fetch(markAll.dataset.url, {
      method: 'POST',
      credentials: 'same-origin',
      headers: { 'X-Requested-With': 'fetch' }
    }).then(function (res) {
      if (!res.ok) throw new Error('HTTP ' + res.status);
      menu.querySelectorAll('.db-notify-item.unread').forEach(function (item) { item.classList.remove('unread'); });
      menu.querySelectorAll('.db-notify-dot').forEach(function (dot) { dot.remove(); });
      var badge = document.getElementById('notification-count');
      if (badge) badge.remove();
      var summary = document.getElementById('notification-summary');
      if (summary) summary.textContent = "You're all caught up";
      document.getElementById('notification').setAttribute('aria-label', 'Notifications');
      menu.dataset.unread = '0';
      markAll.remove();
    }).catch(function () {
      markAll.disabled = false;
    });
  });
});
