package tn.fst.sms.platform.chaos;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ChaosFilterTest {

	private final ChaosState state = new ChaosState();
	private final ChaosFilter filter = new ChaosFilter(state);

	private MockHttpServletResponse call(String path, MockFilterChain chain) throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
		request.setRequestURI(path);
		MockHttpServletResponse response = new MockHttpServletResponse();
		filter.doFilter(request, response, chain);
		return response;
	}

	@Test
	void passesThroughWhenNoChaos() throws Exception {
		MockFilterChain chain = new MockFilterChain();
		MockHttpServletResponse response = call("/enrollments", chain);
		assertThat(chain.getRequest()).isNotNull();
		assertThat(response.getStatus()).isEqualTo(200);
	}

	@Test
	void errorModeAnswers500WithoutReachingTheController() throws Exception {
		state.set(new ChaosState.Snapshot(ChaosState.Mode.ERROR, 0, false));
		MockFilterChain chain = new MockFilterChain();
		MockHttpServletResponse response = call("/enrollments", chain);
		assertThat(chain.getRequest()).isNull();
		assertThat(response.getStatus()).isEqualTo(500);
		assertThat(response.getContentAsString()).contains("simulated internal error");
	}

	@Test
	void unavailableModeAnswers503() throws Exception {
		state.set(new ChaosState.Snapshot(ChaosState.Mode.UNAVAILABLE, 0, false));
		assertThat(call("/enrollments/1", new MockFilterChain()).getStatus()).isEqualTo(503);
	}

	@Test
	void badResponseModeAnswers200WithInvalidJson() throws Exception {
		state.set(new ChaosState.Snapshot(ChaosState.Mode.BAD_RESPONSE, 0, false));
		MockHttpServletResponse response = call("/enrollments", new MockFilterChain());
		assertThat(response.getStatus()).isEqualTo(200);
		assertThat(response.getContentType()).startsWith("application/json");
		assertThat(response.getContentAsString()).doesNotEndWith("}");
	}

	@Test
	void latencyModeDelaysThenHandlesTheRequest() throws Exception {
		state.set(new ChaosState.Snapshot(ChaosState.Mode.LATENCY, 200, false));
		MockFilterChain chain = new MockFilterChain();
		long start = System.nanoTime();
		call("/enrollments", chain);
		long elapsedMs = (System.nanoTime() - start) / 1_000_000;
		assertThat(elapsedMs).isGreaterThanOrEqualTo(200);
		assertThat(chain.getRequest()).isNotNull();
	}

	@Test
	void technicalPathsAreNeverAffected() throws Exception {
		state.set(new ChaosState.Snapshot(ChaosState.Mode.ERROR, 0, false));
		for (String path : new String[] {"/actuator/health", "/chaos", "/lb/whoami", "/v3/api-docs"}) {
			MockFilterChain chain = new MockFilterChain();
			call(path, chain);
			assertThat(chain.getRequest()).as(path).isNotNull();
		}
	}

	@Test
	void delayIsCappedAndNullModeMeansNone() {
		ChaosState.Snapshot saved = state.set(new ChaosState.Snapshot(null, 999_999, true));
		assertThat(saved.mode()).isEqualTo(ChaosState.Mode.NONE);
		assertThat(saved.delayMs()).isEqualTo(30_000);
		assertThat(state.reset()).isEqualTo(ChaosState.Snapshot.NORMAL);
	}
}
