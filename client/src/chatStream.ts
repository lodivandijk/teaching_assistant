/**
 * Manual SSE parsing over `fetch` (not `EventSource`, which can't send a
 * POST body) — see docs/technical-spec.md §1. Every event's data is JSON
 * (see ChatController): `conversation` first, then any mix of `status`,
 * `delta` (reply text as Claude writes it) and `viewer`, then `title` for a
 * new chat, then `done` or `error`.
 */

export interface ChatStreamHandlers {
	onConversation: (id: string, title: string) => void;
	onStatus: (text: string) => void;
	onDelta: (text: string) => void;
	onViewer: (markdown: string) => void;
	onTitle: (title: string) => void;
	onError: (text: string) => void;
}

export interface ConversationSummary {
	id: string;
	title: string;
	updatedAt: string;
}

export interface TranscriptEntry {
	role: "user" | "assistant";
	text: string;
	viewer: string | null;
	at: string;
}

export async function listConversations(): Promise<ConversationSummary[]> {
	const response = await fetch("/api/conversations");
	if (!response.ok) throw new Error(`Request failed (${response.status}).`);
	return response.json();
}

export async function openConversation(id: string): Promise<{ id: string; title: string; messages: TranscriptEntry[] }> {
	const response = await fetch(`/api/conversations/${id}`);
	if (!response.ok) throw new Error(`Request failed (${response.status}).`);
	return response.json();
}

export async function renameConversation(id: string, title: string): Promise<void> {
	await fetch(`/api/conversations/${id}`, {
		method: "PATCH",
		headers: { "Content-Type": "application/json" },
		body: JSON.stringify({ title }),
	});
}

export async function deleteConversation(id: string): Promise<void> {
	await fetch(`/api/conversations/${id}`, { method: "DELETE" });
}

export async function streamChat(
	conversationId: string | null,
	message: string,
	handlers: ChatStreamHandlers,
): Promise<void> {
	let response: Response;
	try {
		response = await fetch("/api/chat/stream", {
			method: "POST",
			headers: { "Content-Type": "application/json" },
			body: JSON.stringify({ conversationId, message }),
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
	let finished = false;

	while (true) {
		const { done, value } = await reader.read();
		if (done) break;
		buffer += decoder.decode(value, { stream: true });

		let boundary = buffer.indexOf("\n\n");
		while (boundary !== -1) {
			if (dispatchEvent(buffer.slice(0, boundary), handlers)) finished = true;
			buffer = buffer.slice(boundary + 2);
			boundary = buffer.indexOf("\n\n");
		}
	}
	if (!finished) {
		handlers.onError("The connection dropped before the reply finished. Anything already done has been saved.");
	}
}

/** @returns true when the event ends the turn (done or error). */
function dispatchEvent(rawEvent: string, handlers: ChatStreamHandlers): boolean {
	let eventName = "message";
	const dataLines: string[] = [];

	for (const line of rawEvent.split("\n")) {
		if (line.startsWith("event:")) {
			eventName = line.slice(6).trim();
		} else if (line.startsWith("data:")) {
			dataLines.push(line.slice(5));
		}
	}
	if (dataLines.length === 0) return false;

	const data = JSON.parse(dataLines.join("\n"));
	switch (eventName) {
		case "conversation":
			handlers.onConversation(data.id, data.title);
			return false;
		case "status":
			handlers.onStatus(data);
			return false;
		case "delta":
			handlers.onDelta(data);
			return false;
		case "viewer":
			handlers.onViewer(data);
			return false;
		case "title":
			handlers.onTitle(data);
			return false;
		case "error":
			handlers.onError(data);
			return true;
		case "done":
			return true;
	}
	return false;
}

export interface DeckTemplateInfo {
	filename: string;
	uploadedAt: string | null;
	builtIn: boolean;
}

export async function getDeckTemplate(): Promise<DeckTemplateInfo> {
	const response = await fetch("/api/deck-template");
	if (!response.ok) throw new Error(`Request failed (${response.status}).`);
	return response.json();
}

/** @returns the new template info, or throws with the server's plain-English reason. */
export async function uploadDeckTemplate(file: File): Promise<DeckTemplateInfo> {
	const body = new FormData();
	body.append("file", file);
	const response = await fetch("/api/deck-template", { method: "POST", body });
	const data = await response.json().catch(() => ({}));
	if (!response.ok) throw new Error(data.error ?? `Upload failed (${response.status}).`);
	return data;
}

export async function resetDeckTemplate(): Promise<DeckTemplateInfo> {
	const response = await fetch("/api/deck-template", { method: "DELETE" });
	return response.json();
}
