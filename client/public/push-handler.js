// Loaded into the generated service worker (vite.config.ts, workbox.importScripts).
// Shows the Sunday parent-update reminder and opens its chat when tapped.
self.addEventListener("push", (event) => {
	const data = event.data ? event.data.json() : {};
	event.waitUntil(
		self.registration.showNotification(data.title || "Teaching assistant", {
			body: data.body || "",
			data: { url: data.url || "/" },
		}),
	);
});

self.addEventListener("notificationclick", (event) => {
	event.notification.close();
	const url = new URL(event.notification.data?.url || "/", self.location.origin).href;
	event.waitUntil(
		(async () => {
			const windows = await self.clients.matchAll({ type: "window", includeUncontrolled: true });
			for (const client of windows) {
				try {
					await client.focus();
					await client.navigate(url);
					return;
				} catch {
					// not ours to steer; open a new window instead
				}
			}
			await self.clients.openWindow(url);
		})(),
	);
});
