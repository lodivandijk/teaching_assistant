import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import { VitePWA } from "vite-plugin-pwa";

// See docs/technical-spec.md §1/§6 — this is a PWA client, offline mode is
// deliberately deferred post-v1 (read-cached only, added once the REST API
// shape has settled). The PWA plugin is wired up now so installability
// (home-screen icon) works from day one; the actual service-worker caching
// strategy for offline reads is future work, not part of this scaffold.
export default defineConfig({
	plugins: [
		react(),
		VitePWA({
			registerType: "autoUpdate",
			// Phone reminders for the Sunday parent update (public/push-handler.js).
			workbox: { importScripts: ["push-handler.js"] },
			manifest: {
				name: "Year 4 Teacher Assistant",
				short_name: "Teacher Assistant",
				start_url: "/",
				display: "standalone",
				background_color: "#ffffff",
				theme_color: "#1f2933",
			},
		}),
	],
	server: {
		proxy: {
			// Dumb byte-serving only (e.g. cached calendar images) — the chat
			// SSE endpoint carries everything else. See docs/technical-spec.md §1.
			"/api": "http://localhost:8080",
		},
	},
});
