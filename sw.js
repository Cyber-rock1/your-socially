const CACHE_NAME = 'your-socially-v31.3-2';
const PRECACHE_URLS = ['./', './index.html', './cover.jpg', './manifest.json', './icon-192.png', './icon-512.png', './cafe.jpg', './river.jpg'];

self.addEventListener('install', (e) => {
  e.waitUntil(
    caches.open(CACHE_NAME)
      .then((cache) => cache.addAll(PRECACHE_URLS).catch(() => {}))
      .then(() => self.skipWaiting())
  );
});

self.addEventListener('activate', (e) => {
  e.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== CACHE_NAME).map((k) => caches.delete(k))))
      .then(() => self.clients.claim())
  );
});

function fetchWithTimeout(req, ms) {
  return new Promise((resolve, reject) => {
    const t = setTimeout(() => reject(new Error('timeout')), ms);
    fetch(req, { cache: 'no-store' }).then((res) => {
      clearTimeout(t);
      resolve(res);
    }).catch((err) => {
      clearTimeout(t);
      reject(err);
    });
  });
}

self.addEventListener('fetch', (e) => {
  const req = e.request;
  if (req.method !== 'GET') return;
  const url = new URL(req.url);

  // 1) ALWAYS fetch version.json live from server
  if (url.pathname.endsWith('version.json')) {
    e.respondWith(fetch(req, { cache: 'no-store' }));
    return;
  }

  // 2) HTML / Navigation: NETWORK-FIRST with fast 2.5s fallback to cache!
  //    This guarantees once you update, reopening NEVER serves the old cached version or loops the update popup,
  //    while offline/slow connections still open smoothly from cache.
  if (req.mode === 'navigate' || url.pathname.endsWith('.html') || url.pathname.endsWith('/')) {
    e.respondWith(
      fetchWithTimeout(req, 2500)
        .then(async (res) => {
          if (res && res.ok) {
            try {
              const cache = await caches.open(CACHE_NAME);
              await cache.put('./index.html', res.clone());
              await cache.put('./', res.clone());
            } catch (_) {}
          }
          return res;
        })
        .catch(() => caches.match('./index.html').then((r) => r || caches.match('./')))
    );
    return;
  }

  // 3) Cache-first for static image assets only
  if (url.origin === self.location.origin && /\.(jpg|jpeg|png|webp|gif|svg)$/i.test(url.pathname)) {
    e.respondWith(
      caches.match(req).then((cached) => {
        if (cached) return cached;
        return fetch(req).then((res) => {
          if (res && res.ok) {
            const copy = res.clone();
            caches.open(CACHE_NAME).then((c) => c.put(req, copy)).catch(() => {});
          }
          return res;
        }).catch(() => cached);
      })
    );
  }
});

self.addEventListener('notificationclick', (e) => {
  const notif = e.notification;
  const data = (notif && notif.data) || {};
  const action = e.action || 'open';
  const callId = data.callId || '';
  const fromUserId = data.fromUserId || '';
  notif.close();

  e.waitUntil(
    self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then((clients) => {
      const targetUrl = './?ys_call_action=' + encodeURIComponent(action)
        + '&ys_call_id=' + encodeURIComponent(callId)
        + '&ys_from=' + encodeURIComponent(fromUserId);
      for (const client of clients) {
        if ('focus' in client) {
          client.focus();
          client.postMessage({ type: 'YS_CALL_NOTIF_ACTION', action, callId, fromUserId });
          return;
        }
      }
      if (self.clients.openWindow) {
        return self.clients.openWindow(targetUrl);
      }
    })
  );
});
