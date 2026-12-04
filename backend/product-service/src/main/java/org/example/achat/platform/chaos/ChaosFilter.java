package org.example.achat.platform.chaos;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Applies the current {@link ChaosState} to business endpoints; technical paths are never affected. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@ConditionalOnProperty(name = "achat.chaos.enabled", havingValue = "true")
public class ChaosFilter extends OncePerRequestFilter {

	private static final List<String> EXCLUDED_PREFIXES =
			List.of("/actuator", "/chaos", "/lb", "/swagger-ui", "/v3/api-docs");

	private final ChaosState chaosState;

	public ChaosFilter(ChaosState chaosState) {
		this.chaosState = chaosState;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		String path = request.getRequestURI();
		return EXCLUDED_PREFIXES.stream().anyMatch(path::startsWith);
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		ChaosState.Snapshot state = chaosState.get();
		switch (state.mode()) {
			case LATENCY -> {
				sleep(state.delayMs());
				chain.doFilter(request, response);
			}
			case ERROR -> problem(response, 500, "Chaos: simulated internal error");
			case UNAVAILABLE -> problem(response, 503, "Chaos: simulated unavailable service");
			case BAD_RESPONSE -> {
				// Valid status and content type, but a body no JSON parser accepts.
				response.setStatus(200);
				response.setContentType(MediaType.APPLICATION_JSON_VALUE);
				response.getOutputStream().write("{\"chaos\": \"truncated payload".getBytes(StandardCharsets.UTF_8));
			}
			default -> chain.doFilter(request, response);
		}
	}

	private static void problem(HttpServletResponse response, int status, String detail) throws IOException {
		response.setStatus(status);
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		String body = "{\"status\":" + status + ",\"title\":\"Chaos\",\"detail\":\"" + detail + "\"}";
		response.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
	}

	private static void sleep(long millis) {
		try {
			Thread.sleep(millis);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
