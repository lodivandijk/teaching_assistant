package com.teachingassistant.delivery;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Security;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import nl.martijndwars.webpush.Encoding;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.PushService;
import nl.martijndwars.webpush.Subscription;
import nl.martijndwars.webpush.Utils;
import org.bouncycastle.jce.ECNamedCurveTable;
import org.bouncycastle.jce.interfaces.ECPrivateKey;
import org.bouncycastle.jce.interfaces.ECPublicKey;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Sends notifications to the devices where Jen turned reminders on (Web
 * Push, so it works from the home-screen app on iPhone and iPad, iOS 16.4+).
 * The signing key pair is generated on first use and kept in app_setting.
 */
@Component
@Slf4j
public class PhoneNotifier {

	public record DeviceSubscription(String endpoint, String p256dh, String auth) {}

	private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();

	private final JdbcTemplate jdbc;
	private final ObjectMapper objectMapper;
	private final String subject;
	private volatile PushService pushService;

	PhoneNotifier(JdbcTemplate jdbc, ObjectMapper objectMapper, @Value("${push.subject}") String subject) {
		this.jdbc = jdbc;
		this.objectMapper = objectMapper;
		this.subject = subject;
		if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
			Security.addProvider(new BouncyCastleProvider());
		}
	}

	/** The public key browsers need to subscribe. */
	public String publicKey() {
		return keys().get("vapid_public_key");
	}

	public void subscribe(DeviceSubscription device) {
		jdbc.update("""
				INSERT INTO push_subscription (endpoint, p256dh, auth) VALUES (?, ?, ?)
				ON CONFLICT (endpoint) DO UPDATE SET p256dh = excluded.p256dh, auth = excluded.auth""",
				device.endpoint(), device.p256dh(), device.auth());
	}

	public void unsubscribe(String endpoint) {
		jdbc.update("DELETE FROM push_subscription WHERE endpoint = ?", endpoint);
	}

	/**
	 * Notifies every subscribed device. Tapping the notification opens {@code url}.
	 * Devices the push service says are gone (uninstalled app, revoked
	 * permission) are forgotten. @return how many devices accepted it.
	 */
	public int notifyAll(String title, String body, String url) {
		List<DeviceSubscription> devices = jdbc.query(
				"SELECT endpoint, p256dh, auth FROM push_subscription",
				(rs, i) -> new DeviceSubscription(rs.getString(1), rs.getString(2), rs.getString(3)));
		int delivered = 0;
		for (DeviceSubscription device : devices) {
			try {
				String payload = objectMapper.writeValueAsString(Map.of("title", title, "body", body, "url", url));
				int status = service()
						.send(new Notification(
								new Subscription(device.endpoint(), new Subscription.Keys(device.p256dh(), device.auth())),
								payload), Encoding.AES128GCM)
						.getStatusLine()
						.getStatusCode();
				if (status == 404 || status == 410) {
					unsubscribe(device.endpoint());
				} else if (status >= 200 && status < 300) {
					delivered++;
				} else {
					log.warn("Push to {} returned {}", device.endpoint(), status);
				}
			} catch (Exception e) {
				log.warn("Push to {} failed", device.endpoint(), e);
			}
		}
		return delivered;
	}

	private PushService service() throws Exception {
		if (pushService == null) {
			Map<String, String> keys = keys();
			pushService = new PushService(keys.get("vapid_public_key"), keys.get("vapid_private_key"), subject);
		}
		return pushService;
	}

	private Map<String, String> keys() {
		Map<String, String> keys = readKeys();
		if (keys.size() == 2) {
			return keys;
		}
		try {
			KeyPairGenerator generator = KeyPairGenerator.getInstance("ECDH", BouncyCastleProvider.PROVIDER_NAME);
			generator.initialize(ECNamedCurveTable.getParameterSpec("prime256v1"));
			KeyPair pair = generator.generateKeyPair();
			// Two app instances starting at once keep whichever pair was saved first.
			jdbc.update("INSERT INTO app_setting (name, value) VALUES ('vapid_public_key', ?), ('vapid_private_key', ?)"
							+ " ON CONFLICT (name) DO NOTHING",
					B64.encodeToString(Utils.encode((ECPublicKey) pair.getPublic())),
					B64.encodeToString(Utils.encode((ECPrivateKey) pair.getPrivate())));
		} catch (Exception e) {
			throw new IllegalStateException("Could not create the notification signing key", e);
		}
		return readKeys();
	}

	private Map<String, String> readKeys() {
		return Map.copyOf(jdbc.query(
						"SELECT name, value FROM app_setting WHERE name IN ('vapid_public_key', 'vapid_private_key')",
						(rs, i) -> Map.entry(rs.getString(1), rs.getString(2)))
				.stream()
				.collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)));
	}
}
