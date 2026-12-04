package org.example.achat.platform;

import java.net.InetAddress;
import java.net.UnknownHostException;

import org.springframework.core.env.Environment;

/**
 * Identifies this running instance (host name + port). Two instances of the same service
 * report different ids, which makes load balancing visible in the X-Instance-Id header
 * and on {@code GET /lb/whoami}. Built from the {@link Environment}: {@code INSTANCE_NAME}
 * if set (Docker Compose sets it), otherwise the host name.
 */
public record InstanceInfo(String service, String instanceId) {

	public static InstanceInfo from(Environment environment) {
		String service = environment.getProperty("spring.application.name", "unknown");
		String name = environment.getProperty("INSTANCE_NAME", "");
		String port = environment.getProperty("server.port", "8080");
		return new InstanceInfo(service, (name.isBlank() ? localHostName() : name) + ":" + port);
	}

	private static String localHostName() {
		try {
			return InetAddress.getLocalHost().getHostName();
		} catch (UnknownHostException e) {
			return "localhost";
		}
	}
}
