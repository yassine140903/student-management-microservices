package org.example.achat.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

import feign.FeignException;
import feign.Request;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.example.achat.facture.dto.ProductResponse;
import org.example.achat.facture.entities.DetailFacture;
import org.example.achat.facture.entities.Facture;
import org.example.achat.facture.repositories.FactureRepository;
import org.example.achat.facture.services.IFactureService;
import org.example.achat.platform.chaos.ChaosState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Runs the real Resilience4j aspects (Retry + CircuitBreaker + fallback) around mocked Feign clients.
 * The retry/circuit-breaker settings mirror config-repo/purchase-service.yml, except a 10 ms wait.
 */
@SpringBootTest(properties = {
		"achat.chaos.enabled=true",
		"resilience4j.retry.configs.downstream.max-attempts=3",
		"resilience4j.retry.configs.downstream.wait-duration=10ms",
		"resilience4j.retry.configs.downstream.retry-exceptions[0]=feign.RetryableException",
		"resilience4j.retry.configs.downstream.retry-exceptions[1]=feign.FeignException$ServiceUnavailable",
		"resilience4j.retry.configs.downstream.retry-exceptions[2]=feign.FeignException$InternalServerError",
		"resilience4j.retry.configs.downstream.ignore-exceptions[0]=feign.FeignException$NotFound",
		"resilience4j.retry.instances.productClient.base-config=downstream",
		"resilience4j.retry.instances.supplierClient.base-config=downstream",
		"resilience4j.circuitbreaker.configs.downstream.minimum-number-of-calls=100",
		"resilience4j.circuitbreaker.configs.downstream.ignore-exceptions[0]=feign.FeignException$NotFound",
		"resilience4j.circuitbreaker.instances.productClient.base-config=downstream",
		"resilience4j.circuitbreaker.instances.supplierClient.base-config=downstream"
})
@ActiveProfiles("test")
class ResilienceTest {

	private static final Request REQUEST = Request.create(Request.HttpMethod.GET, "http://downstream/x",
			Map.of(), null, StandardCharsets.UTF_8, null);

	@MockitoBean
	ProductClient productClient;
	@MockitoBean
	SupplierClient supplierClient;
	@MockitoBean
	MisroutedProductClient misroutedProductClient;

	@Autowired
	ResilientProductClient resilientProductClient;
	@Autowired
	ResilientSupplierClient resilientSupplierClient;
	@Autowired
	IFactureService factureService;
	@Autowired
	FactureRepository factureRepository;
	@Autowired
	ChaosState chaosState;
	@Autowired
	CircuitBreakerRegistry circuitBreakerRegistry;

	@BeforeEach
	void resetState() {
		chaosState.reset();
		circuitBreakerRegistry.getAllCircuitBreakers().forEach(cb -> cb.reset());
	}

	@AfterEach
	void cleanUp() {
		factureRepository.deleteAll();
		chaosState.reset();
	}

	private static FeignException.ServiceUnavailable unavailable() {
		return new FeignException.ServiceUnavailable("down", REQUEST, null, null);
	}

	@Test
	void supplierDownIsRetriedThreeTimesThenBecomes503() {
		when(supplierClient.getSupplier(7L)).thenThrow(unavailable());

		assertThatThrownBy(() -> resilientSupplierClient.getSupplier(7L))
				.isInstanceOf(SupplierServiceUnavailableException.class);
		verify(supplierClient, times(3)).getSupplier(7L);
	}

	@Test
	void unknownSupplierIsNotRetriedAndStaysA404() {
		when(supplierClient.getSupplier(8L))
				.thenThrow(new FeignException.NotFound("missing", REQUEST, null, null));

		assertThatThrownBy(() -> resilientSupplierClient.getSupplier(8L))
				.isInstanceOf(SupplierNotFoundException.class);
		verify(supplierClient, times(1)).getSupplier(8L);
	}

	@Test
	void productRecoversWhenALaterAttemptSucceeds() {
		ProductResponse product = new ProductResponse(1L, "P1", "Product", 10f, null, null);
		when(productClient.getProduct(1L)).thenThrow(unavailable()).thenReturn(product);

		assertThat(resilientProductClient.getProduct(1L)).isEqualTo(product);
		verify(productClient, times(2)).getProduct(1L);
	}

	@Test
	void invoiceReadsDegradeWhenProductServiceIsDown() {
		Facture facture = new Facture();
		facture.setArchivee(false);
		DetailFacture detail = new DetailFacture();
		detail.setProduitId(1L);
		detail.setQteCommandee(1);
		detail.setPourcentageRemise(0);
		detail.setFacture(facture);
		facture.setDetailsFacture(Set.of(detail));
		factureRepository.save(facture);
		when(productClient.getProduct(anyLong())).thenThrow(unavailable());

		var factures = factureService.retrieveAllFactures();

		assertThat(factures).hasSize(1);
		assertThat(factures.get(0).isDegraded()).isTrue();
		assertThat(factures.get(0).getDetailsFacture()).allSatisfy(d -> assertThat(d.getProduit()).isNull());
	}

	@Test
	void invoiceCreationDoesNotDegradeItFailsWith503() {
		Facture facture = new Facture();
		DetailFacture detail = new DetailFacture();
		detail.setProduitId(1L);
		detail.setQteCommandee(1);
		detail.setPourcentageRemise(0);
		facture.setDetailsFacture(Set.of(detail));
		when(productClient.getProduct(anyLong())).thenThrow(unavailable());

		assertThatThrownBy(() -> factureService.addFacture(facture))
				.isInstanceOf(ProductServiceUnavailableException.class);
		assertThat(factureRepository.count()).isZero();
	}

	@Test
	void misrouteSwitchSendsCallsToTheMisconfiguredClient() {
		chaosState.set(new ChaosState.Snapshot(ChaosState.Mode.NONE, 0, true));
		when(misroutedProductClient.getProduct(2L)).thenThrow(unavailable());

		assertThatThrownBy(() -> resilientProductClient.getProduct(2L))
				.isInstanceOf(ProductServiceUnavailableException.class);
		verify(misroutedProductClient, times(3)).getProduct(2L);
		verify(productClient, never()).getProduct(2L);
		reset(misroutedProductClient);
	}
}
