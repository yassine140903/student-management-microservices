package org.example.achat.platform.chaos;

import java.util.concurrent.atomic.AtomicReference;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Failure currently injected into this instance's business endpoints. Changed at runtime through
 * {@link ChaosController}; reset to {@link Mode#NONE} on restart. Only exists when
 * {@code achat.chaos.enabled=true} (set in config-repo/application.yml, for local development).
 */
@Component
@ConditionalOnProperty(name = "achat.chaos.enabled", havingValue = "true")
public class ChaosState {

	public enum Mode {
		/** Normal behaviour. */
		NONE,
		/** Every business request waits {@code delayMs} before being handled (latency failure). */
		LATENCY,
		/** Every business request answers 500 (incorrect response, server side). */
		ERROR,
		/** Every business request answers 200 with a body that is not valid JSON (incorrect response). */
		BAD_RESPONSE,
		/** Every business request answers 503 (service unavailable). */
		UNAVAILABLE
	}

	/**
	 * @param mode     failure applied to business endpoints
	 * @param delayMs  delay used by {@link Mode#LATENCY}
	 * @param misroute when true, outgoing Feign calls use a wrong service name (network / URL misconfiguration).
	 *                 Only purchase-service makes outgoing calls.
	 */
	public record Snapshot(Mode mode, long delayMs, boolean misroute) {

		public static final Snapshot NORMAL = new Snapshot(Mode.NONE, 0, false);
	}

	private final AtomicReference<Snapshot> current = new AtomicReference<>(Snapshot.NORMAL);

	public Snapshot get() {
		return current.get();
	}

	public Snapshot set(Snapshot snapshot) {
		Snapshot sanitized = new Snapshot(
				snapshot.mode() == null ? Mode.NONE : snapshot.mode(),
				Math.max(0, Math.min(snapshot.delayMs(), 30_000)),
				snapshot.misroute());
		current.set(sanitized);
		return sanitized;
	}

	public Snapshot reset() {
		current.set(Snapshot.NORMAL);
		return Snapshot.NORMAL;
	}
}
