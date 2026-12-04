package tn.fst.sms.platform.chaos;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Turns failure injection on and off at runtime. Exists only when {@code sms.chaos.enabled=true}. */
@RestController
@ConditionalOnProperty(name = "sms.chaos.enabled", havingValue = "true")
@RequestMapping("/chaos")
public class ChaosController {

	private final ChaosState chaosState;
	/** What {@code /chaos/crash} does after its short delay; tests replace it so the JVM survives. */
	private Runnable haltAction = () -> Runtime.getRuntime().halt(1);

	public ChaosController(ChaosState chaosState) {
		this.chaosState = chaosState;
	}

	@GetMapping
	public ChaosState.Snapshot get() {
		return chaosState.get();
	}

	/**
	 * Replaces the whole state. Fields left out of the body take their normal value, so
	 * {@code {"mode":"UNAVAILABLE"}} is enough. The body uses boxed types because Jackson 3
	 * refuses to map a missing field onto a primitive.
	 */
	@PutMapping
	public ChaosState.Snapshot set(@RequestBody ChaosRequest request) {
		return chaosState.set(new ChaosState.Snapshot(
				request.mode(),
				request.delayMs() == null ? 0 : request.delayMs(),
				Boolean.TRUE.equals(request.misroute())));
	}

	@DeleteMapping
	public ChaosState.Snapshot reset() {
		return chaosState.reset();
	}

	/** Body of {@code PUT /chaos}; every field is optional. */
	public record ChaosRequest(ChaosState.Mode mode, Long delayMs, Boolean misroute) {
	}

	/**
	 * Stops the JVM with exit code 1, as a crash would. Docker's restart policy brings the
	 * container back; the scenario page watches the service disappear and recover.
	 */
	@PostMapping("/crash")
	@ResponseStatus(HttpStatus.ACCEPTED)
	public void crash() {
		Thread crasher = new Thread(() -> {
			try {
				Thread.sleep(300);
			} catch (InterruptedException ignored) {
				Thread.currentThread().interrupt();
			}
			haltAction.run();
		}, "chaos-crash");
		crasher.setDaemon(false);
		crasher.start();
	}

	void setHaltAction(Runnable haltAction) {
		this.haltAction = haltAction;
	}
}
