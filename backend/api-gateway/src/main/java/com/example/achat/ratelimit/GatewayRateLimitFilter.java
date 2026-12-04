package com.example.achat.ratelimit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Resilience4j RateLimiter in front of every business API. Each resource (first path segment:
 * {@code /produits}, {@code /facture}, ...) gets its own limiter, named {@code api-<segment>}, with
 * the shared {@code default} config (5 calls per second, no waiting, in config-repo/api-gateway.yml).
 * Above the limit the gateway answers 429 without calling the service.
 *
 * <p>Calls between services (Feign) do not go through the gateway, so they are never limited here.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class GatewayRateLimitFilter extends OncePerRequestFilter {

	/** Technical paths: gateway actuator and the scenario page's control routes. */
	private static final List<String> EXCLUDED_PREFIXES = List.of("/actuator", "/svc/");

	private final RateLimiterRegistry registry;

	public GatewayRateLimitFilter(RateLimiterRegistry registry) {
		this.registry = registry;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		String path = request.getRequestURI();
		return "/".equals(path) || EXCLUDED_PREFIXES.stream().anyMatch(path::startsWith)
				|| "OPTIONS".equals(request.getMethod());
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		RateLimiter limiter = registry.rateLimiter("api-" + firstSegment(request.getRequestURI()));
		boolean permitted = limiter.acquirePermission();
		response.setHeader("X-RateLimit-Limit", String.valueOf(limiter.getRateLimiterConfig().getLimitForPeriod()));
		response.setHeader("X-RateLimit-Remaining",
				String.valueOf(Math.max(0, limiter.getMetrics().getAvailablePermissions())));
		if (permitted) {
			chain.doFilter(request, response);
			return;
		}
		response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
		response.setHeader("Retry-After", "1");
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		String body = "{\"status\":429,\"title\":\"Too Many Requests\",\"detail\":\"Rate limit of "
				+ limiter.getRateLimiterConfig().getLimitForPeriod() + " requests per "
				+ limiter.getRateLimiterConfig().getLimitRefreshPeriod().toMillis() + " ms exceeded for "
				+ limiter.getName() + "\"}";
		response.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
	}

	static String firstSegment(String path) {
		String trimmed = path.startsWith("/") ? path.substring(1) : path;
		int slash = trimmed.indexOf('/');
		String segment = slash < 0 ? trimmed : trimmed.substring(0, slash);
		return segment.isEmpty() ? "root" : segment;
	}
}
