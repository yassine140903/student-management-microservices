package tn.fst.sms.platform.chaos;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

/** {@code POST /chaos/crash} answers first, then stops the JVM; here the stop is replaced by a latch. */
class ChaosCrashTest {

	@Test
	void crashAnswersThenHaltsOnAnotherThread() throws InterruptedException {
		ChaosController controller = new ChaosController(new ChaosState());
		CountDownLatch halted = new CountDownLatch(1);
		controller.setHaltAction(halted::countDown);

		controller.crash();

		assertThat(halted.getCount()).as("not halted while answering").isEqualTo(1);
		assertThat(halted.await(5, TimeUnit.SECONDS)).as("halted after the delay").isTrue();
	}

	@Test
	void getReturnsTheCurrentState() {
		ChaosState state = new ChaosState();
		state.set(new ChaosState.Snapshot(ChaosState.Mode.ERROR, 0, true));

		assertThat(new ChaosController(state).get()).isEqualTo(new ChaosState.Snapshot(ChaosState.Mode.ERROR, 0, true));
	}
}
