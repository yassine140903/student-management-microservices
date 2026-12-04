package org.example.achat.platform;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Adds {@code X-Instance-Id: host:port} to every response so callers can see which instance answered. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class InstanceIdFilter extends OncePerRequestFilter {

	public static final String HEADER = "X-Instance-Id";

	private final InstanceInfo instanceInfo;

	public InstanceIdFilter(Environment environment) {
		this.instanceInfo = InstanceInfo.from(environment);
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		response.setHeader(HEADER, instanceInfo.instanceId());
		chain.doFilter(request, response);
	}
}
