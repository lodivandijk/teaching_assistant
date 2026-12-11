/**
 * Voice in the chat, using only what the browser has built in (no extra
 * service or cost): dictation into the message box, and reading replies
 * aloud. Both use British English. See decisions-log 2026-12-11.
 */

// Not in TypeScript's DOM types yet; Safari and Chrome ship it prefixed.
interface Recognition {
	lang: string;
	continuous: boolean;
	interimResults: boolean;
	onresult: ((event: { resultIndex: number; results: ArrayLike<{ isFinal: boolean; 0: { transcript: string } }> }) => void) | null;
	onend: (() => void) | null;
	onerror: ((event: { error: string }) => void) | null;
	start(): void;
	stop(): void;
}

type RecognitionConstructor = new () => Recognition;

function recognitionConstructor(): RecognitionConstructor | undefined {
	const w = window as unknown as { SpeechRecognition?: RecognitionConstructor; webkitSpeechRecognition?: RecognitionConstructor };
	return w.SpeechRecognition ?? w.webkitSpeechRecognition;
}

/** The microphone only works on the secure (https) address, and not in every browser. */
export const canDictate = window.isSecureContext && recognitionConstructor() !== undefined;

export const canReadAloud = "speechSynthesis" in window;

/**
 * Starts dictation. {@code onText} gets the full text heard so far (final
 * and still-changing words) each time it changes; {@code onEnd} runs once
 * listening stops, with a plain-English reason if it failed.
 * @returns a function that stops listening.
 */
export function startDictation(onText: (text: string) => void, onEnd: (problem?: string) => void): () => void {
	const Ctor = recognitionConstructor();
	if (!Ctor) {
		onEnd("Speaking isn't available in this browser.");
		return () => undefined;
	}
	const recognition = new Ctor();
	recognition.lang = "en-GB";
	recognition.continuous = true;
	recognition.interimResults = true;
	let problem: string | undefined;
	recognition.onresult = (event) => {
		let text = "";
		for (let i = 0; i < event.results.length; i++) {
			text += event.results[i][0].transcript;
		}
		onText(text);
	};
	recognition.onerror = (event) => {
		if (event.error === "not-allowed" || event.error === "service-not-allowed") {
			problem = "The microphone is blocked. Allow it for this app in the device's Settings.";
		} else if (event.error !== "no-speech" && event.error !== "aborted") {
			problem = "Couldn't hear that. Try again, or use the keyboard's microphone key.";
		}
	};
	recognition.onend = () => onEnd(problem);
	recognition.start();
	return () => recognition.stop();
}

/** Plain text of a reply for reading aloud: no Markdown or WhatsApp symbols or emoji, links read by their words. */
export function spokenText(html: string): string {
	const element = document.createElement("div");
	element.innerHTML = html;
	// The parent-notice card's buttons aren't part of what to say.
	element.querySelectorAll("button, .parent-notice-actions, .parent-notice-label").forEach((node) => node.remove());
	return (element.textContent ?? "")
		.replace(/\p{Extended_Pictographic}\uFE0F?/gu, " ") // emoji would be read out by name
		.replace(/[*_~]/g, "") // WhatsApp bold/italic marks in a parent message
		.replace(/\s+/g, " ")
		.trim();
}

function britishVoice(): SpeechSynthesisVoice | undefined {
	const voices = speechSynthesis.getVoices();
	return (
		voices.find((v) => v.lang === "en-GB" && v.localService) ??
		voices.find((v) => v.lang === "en-GB") ??
		voices.find((v) => v.lang.startsWith("en"))
	);
}

/** Reads text aloud, stopping anything already being read. {@code onEnd} runs when it finishes or is stopped. */
export function readAloud(text: string, onEnd: () => void): void {
	speechSynthesis.cancel();
	const utterance = new SpeechSynthesisUtterance(text);
	utterance.lang = "en-GB";
	const voice = britishVoice();
	if (voice) utterance.voice = voice;
	utterance.onend = onEnd;
	utterance.onerror = onEnd;
	speechSynthesis.speak(utterance);
}

export function stopReading(): void {
	speechSynthesis.cancel();
}
