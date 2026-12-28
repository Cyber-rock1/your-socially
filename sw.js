const CACHE_NAME = 'your-socially-v26-4';
const PRECACHE_URLS = ['./', './index.html', './cover.jpg', './cafe.jpg', './river.jpg'];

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

self.addEventListener('fetch', (e) => {
  const req = e.request;
  if (req.method !== 'GET') return;
  const url = new URL(req.url);

  // Never serve stale version.json
  if (url.pathname.endsWith('version.json')) {
    e.respondWith(fetch(req, { cache: 'no-store' }));
    return;
  }

  // Network-first for HTML navigations, fallback to cached index.html so app works offline!
  if (req.mode === 'navigate' || url.pathname.endsWith('.html') || url.pathname.endsWith('/')) {
    e.respondWith(
      fetch(req, { cache: 'no-store' })
        .then((res) => {
          if (res && res.ok) {
            const copy = res.clone();
            caches.open(CACHE_NAME).then((c) => c.put('./index.html', copy)).catch(() => {});
          }
          return res;
        })
        .catch(() => caches.match('./index.html').then((r) => r || caches.match('./')))
    );
    return;
  }

  // Cache images & static assets as user views them so offline browsing keeps showing them
  if (req.destination === 'image' || req.destination === 'style' || req.destination === 'script' || req.destination === 'font') {
    e.respondWith(
      caches.match(req).then((cached) => {
        const net = fetch(req)
          .then((res) => {
            if (res && (res.ok || res.type === 'opaque')) {
              const copy = res.clone();
              caches.open(CACHE_NAME).then((c) => c.put(req, copy)).catch(() => {});
            }
            return res;
          })
          .catch(() => cached);
        return cached || net;
      })
    );
    return;
  }

  e.respondWith(fetch(req).catch(() => caches.match(req)));
});

// Incoming Call OS Notification Click Handler (Answer / Decline / Open)
self.addEventListener('notificationclick', (e) => {
  const notif = e.notification;
  const data = (notif && notif.data) || {};
  const action = e.action || 'open';
  const callId = data.callId || '';
  const fromUserId = data.fromUserId || '';
  const notifType = data.type || (callId ? 'incoming-call' : 'message');
  if (notif) notif.close();

  e.waitUntil(
    self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then((clientList) => {
      for (const client of clientList) {
        if ('focus' in client) {
          client.focus();
          if (notifType === 'message' && fromUserId) {
            client.postMessage({
              type: 'ys-msg-notif-open',
              fromUserId: fromUserId
            });
          } else {
            client.postMessage({
              type: 'ys-call-notif-action',
              action: action,
              callId: callId
            });
          }
          return;
        }
      }
      if (self.clients.openWindow) {
        let target = './index.html';
        if (notifType === 'message' && fromUserId) {
          target = './index.html?openChat=' + encodeURIComponent(fromUserId);
        } else if (callId) {
          target = './index.html?incomingCall=' + encodeURIComponent(callId) + '&action=' + encodeURIComponent(action);
        }
        return self.clients.openWindow(target);
      }
    })
  );
});

// Web Push Listener (supports future server-side FCM / Web Push wakeup)
self.addEventListener('push', (e) => {
  let payload = {};
  try { payload = e.data ? e.data.json() : {}; } catch (_) {
    payload = { title: 'Incoming Call', body: e.data ? e.data.text() : 'Someone is calling you on Your Socially.' };
  }
  const callerName = payload.callerName || payload.title || 'Your Socially';
  const isVideo = !!payload.isVideo;
  const callId = payload.callId || '';
  const options = {
    body: payload.body || (callerName + (isVideo ? ' is video calling you' : ' is calling you')),
    icon: payload.icon || './cover.jpg',
    badge: './cover.jpg',
    tag: callId ? ('ys-incoming-call-' + callId) : 'ys-incoming-call',
    renotify: true,
    requireInteraction: true,
    vibrate: [500, 250, 500, 250, 500, 250, 500],
    data: { callId: callId, type: 'incoming-call' },
    actions: [
      { action: 'accept', title: 'Answer' },
      { action: 'decline', title: 'Decline' }
    ]
  };
  e.waitUntil(
    self.registration.showNotification(
      (isVideo ? 'Video Call · ' : 'Voice Call · ') + callerName,
      options
    )
  );
});
