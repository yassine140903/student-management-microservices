package tn.fst.sms.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class GatewayRateLimitFilterTest {

	private final RateLimiterRegistry registry = RateLimiterRegistry.of(RateLimiterConfig.custom()
			.limitForPeriod(5)
			.limitRefreshPeriod(Duration.ofSeconds(10))
			.timeoutDuration(Duration.ZERO)
			.build());
	private final GatewayRateLimitFilter filter = new GatewayRateLimitFilter(registry);

	private int call(String path) throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
		request.setRequestURI(path);
		MockHttpServletResponse response = new MockHttpServletResponse();
		filter.doFilter(request, response, new MockFilterChain());
		return response.getStatus();
	}

	@Test
	void allowsFiveCallsPerPeriodThenAnswers429() throws Exception {
		for (int i = 0; i < 5; i++) {
			assertThat(call("/students")).isEqualTo(200);
		}
		assertThat(call("/students/3")).isEqualTo(429);
	}

	@Test
	void eachResourceHasItsOwnLimit() throws Exception {
		for (int i = 0; i < 5; i++) {
			call("/students");
		}
		assertThat(call("/students")).isEqualTo(429);
		assertThat(call("/courses")).isEqualTo(200);
	}

	@Test
	void technicalPathsAreNotLimited() throws Exception {
		for (int i = 0; i < 20; i++) {
			assertThat(call("/actuator/health")).isEqualTo(200);
			assertThat(call("/svc/course-service/lb/whoami")).isEqualTo(200);
		}
	}

	@Test
	void firstSegmentNamesTheLimiter() {
		assertThat(GatewayRateLimitFilter.firstSegment("/enrollments/4/details")).isEqualTo("enrollments");
		assertThat(GatewayRateLimitFilter.firstSegment("/students")).isEqualTo("students");
	}
}
