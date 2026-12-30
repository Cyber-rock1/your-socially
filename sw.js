const CACHE_NAME = 'your-socially-v32.0-1';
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

  // 1) version.json: live check with graceful offline fallback
  if (url.pathname.endsWith('version.json')) {
    e.respondWith(
      fetchWithTimeout(req, 4000).catch(() => new Response('{}', { headers: { 'Content-Type': 'application/json' } }))
    );
    return;
  }

  // 2) HTML / Navigation: INSTANT STALE-WHILE-REVALIDATE!
  //    Serves cached index.html in <5ms (zero blank hang on slow 2G/3G/48KBps networks),
  //    and silently refreshes cache in the background for the next launch.
  if (req.mode === 'navigate' || url.pathname.endsWith('.html') || url.pathname.endsWith('/')) {
    e.respondWith(
      caches.open(CACHE_NAME).then((cache) => {
        return cache.match('./index.html').then((cached) => {
          const networkPromise = fetch(req, { cache: 'no-store' })
            .then((res) => {
              if (res && res.ok) {
                cache.put('./index.html', res.clone()).catch(() => {});
                cache.put('./', res.clone()).catch(() => {});
              }
              return res;
            })
            .catch(() => cached);

          if (cached) {
            e.waitUntil(networkPromise);
            return cached;
          }
          return networkPromise.then((res) => res || cache.match('./'));
        });
      })
    );
    return;
  }

  // 3) Cache-first for static image assets & manifest
  if (url.origin === self.location.origin && /\.(jpg|jpeg|png|webp|gif|svg|json)$/i.test(url.pathname)) {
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
