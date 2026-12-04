package org.example.achat.platform;

import java.util.Map;

import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Load-balancing probe: tells the caller which instance handled the request. */
@RestController
@RequestMapping("/lb")
public class LbController {

	private final InstanceInfo instanceInfo;

	public LbController(Environment environment) {
		this.instanceInfo = InstanceInfo.from(environment);
	}

	@GetMapping("/whoami")
	public Map<String, String> whoami() {
		return Map.of("service", instanceInfo.service(), "instanceId", instanceInfo.instanceId());
	}
}
