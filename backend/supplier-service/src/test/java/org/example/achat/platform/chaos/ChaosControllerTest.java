package org.example.achat.platform.chaos;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** The scenario page sends partial bodies such as {"mode":"UNAVAILABLE"}: they must be accepted. */
@WebMvcTest(controllers = ChaosController.class, properties = "achat.chaos.enabled=true")
@Import({ ChaosState.class, ChaosFilter.class })
class ChaosControllerTest {

	@Autowired
	private MockMvc mvc;

	@Test
	void acceptsABodyWithOnlyTheMode() throws Exception {
		mvc.perform(put("/chaos").contentType(MediaType.APPLICATION_JSON).content("{\"mode\":\"UNAVAILABLE\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.mode").value("UNAVAILABLE"))
				.andExpect(jsonPath("$.delayMs").value(0))
				.andExpect(jsonPath("$.misroute").value(false));
	}

	@Test
	void acceptsABodyWithOnlyMisroute() throws Exception {
		mvc.perform(put("/chaos").contentType(MediaType.APPLICATION_JSON).content("{\"misroute\":true}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.mode").value("NONE"))
				.andExpect(jsonPath("$.misroute").value(true));
	}

	@Test
	void clampsTheDelayAndResets() throws Exception {
		mvc.perform(put("/chaos").contentType(MediaType.APPLICATION_JSON)
						.content("{\"mode\":\"LATENCY\",\"delayMs\":999999}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.delayMs").value(30000));
		mvc.perform(delete("/chaos"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.mode").value("NONE"));
	}
}
