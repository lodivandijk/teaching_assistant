/**
 * Manual SSE parsing over `fetch` (not `EventSource`, which can't send a
 * POST body) — see docs/technical-spec.md §1. The backend
 * (ChatController) emits `status` events per tool call, then a `viewer`
 * event (if a rendering tool ran this turn) and a final `message` event.
 */

export interface ChatStreamHandlers {
	onStatus: (text: string) => void;
	onViewer: (markdown: string) => void;
	onMessage: (text: string) => void;
	onError: (text: string) => void;
}

export async function streamChat(sessionId: string, message: string, handlers: ChatStreamHandlers): Promise<void> {
	let response: Response;
	try {
		response = await fetch("/api/chat/stream", {
			method: "POST",
			headers: { "Content-Type": "application/json" },
			body: JSON.stringify({ sessionId, message }),
		});
	} catch (err) {
		handlers.onError(`Could not reach the server: ${(err as Error).message}`);
		return;
	}

	if (!response.ok || !response.body) {
		handlers.onError(`Request failed (${response.status}).`);
		return;
	}

	const reader = response.body.getReader();
	const decoder = new TextDecoder();
	let buffer = "";

	while (true) {
		const { done, value } = await reader.read();
		if (done) break;
		buffer += decoder.decode(value, { stream: true });

		let boundary = buffer.indexOf("\n\n");
		while (boundary !== -1) {
			dispatchEvent(buffer.slice(0, boundary), handlers);
			buffer = buffer.slice(boundary + 2);
			boundary = buffer.indexOf("\n\n");
		}
	}
}

function dispatchEvent(rawEvent: string, handlers: ChatStreamHandlers): void {
	let eventName = "message";
	const dataLines: string[] = [];

	for (const line of rawEvent.split("\n")) {
		if (line.startsWith("event:")) {
			eventName = line.slice(6).trim();
		} else if (line.startsWith("data:")) {
			dataLines.push(line.slice(5).replace(/^ /, ""));
		}
	}

	const data = dataLines.join("\n");
	switch (eventName) {
		case "status":
			handlers.onStatus(data);
			break;
		case "viewer":
			handlers.onViewer(data);
			break;
		case "message":
			handlers.onMessage(data);
			break;
		case "error":
			handlers.onError(data);
			break;
	}
}
