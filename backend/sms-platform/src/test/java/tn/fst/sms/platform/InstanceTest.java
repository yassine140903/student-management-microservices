package tn.fst.sms.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.servlet.MockMvc;

/** Load balancing is visible: every response names the instance that answered. */
@WebMvcTest(controllers = LbController.class,
		properties = { "spring.application.name=demo-service", "INSTANCE_NAME=demo-1", "server.port=8099" })
@Import(InstanceIdFilter.class)
class InstanceTest {

	@Autowired
	private MockMvc mvc;

	@Test
	void whoamiNamesTheServiceAndTheInstance() throws Exception {
		mvc.perform(get("/lb/whoami"))
				.andExpect(status().isOk())
				.andExpect(header().string(InstanceIdFilter.HEADER, "demo-1:8099"))
				.andExpect(jsonPath("$.service").value("demo-service"))
				.andExpect(jsonPath("$.instanceId").value("demo-1:8099"));
	}

	@Test
	void withoutAnInstanceNameTheHostNameIsUsed() {
		InstanceInfo info = InstanceInfo.from(new MockEnvironment());
		assertThat(info.service()).isEqualTo("unknown");
		assertThat(info.instanceId()).endsWith(":8080").doesNotStartWith(":");
	}
}
