import React from "react";
import ReactDOM from "react-dom/client";
import App from "./App";
import "./App.css";
import { registerSW } from "virtual:pwa-register";

// Look for a new version whenever the app is opened or brought back to the
// front, and hourly while it stays open; a new version reloads the page.
// Without this the home-screen app can keep showing an old version.
registerSW({
	immediate: true,
	onRegisteredSW(_url, registration) {
		if (!registration) return;
		const check = () => void registration.update().catch(() => undefined);
		document.addEventListener("visibilitychange", () => {
			if (document.visibilityState === "visible") check();
		});
		setInterval(check, 60 * 60 * 1000);
	},
});

ReactDOM.createRoot(document.getElementById("root")!).render(
	<React.StrictMode>
		<App />
	</React.StrictMode>,
);
