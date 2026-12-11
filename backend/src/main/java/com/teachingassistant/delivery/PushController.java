package com.teachingassistant.delivery;

import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Turning phone reminders on and off for a device, and a test notification. */
@RestController
@RequiredArgsConstructor
public class PushController {

	private final PhoneNotifier phoneNotifier;

	/** The browser's own PushSubscription JSON. */
	public record SubscriptionRequest(String endpoint, Keys keys) {
		public record Keys(String p256dh, String auth) {}
	}

	public record EndpointRequest(String endpoint) {}

	@GetMapping("/api/push/public-key")
	public Map<String, String> publicKey() {
		return Map.of("publicKey", phoneNotifier.publicKey());
	}

	@PostMapping("/api/push/subscriptions")
	public ResponseEntity<Void> subscribe(@RequestBody SubscriptionRequest request) {
		if (request.endpoint() == null || request.keys() == null
				|| request.keys().p256dh() == null || request.keys().auth() == null) {
			return ResponseEntity.badRequest().build();
		}
		phoneNotifier.subscribe(new PhoneNotifier.DeviceSubscription(
				request.endpoint(), request.keys().p256dh(), request.keys().auth()));
		return ResponseEntity.noContent().build();
	}

	@DeleteMapping("/api/push/subscriptions")
	public ResponseEntity<Void> unsubscribe(@RequestBody EndpointRequest request) {
		phoneNotifier.unsubscribe(request.endpoint());
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/api/push/test")
	public Map<String, Integer> test() {
		return Map.of("delivered", phoneNotifier.notifyAll(
				"Reminders are on", "You'll get a note here on Sunday evenings when the parent update is ready.", "/"));
	}
}
