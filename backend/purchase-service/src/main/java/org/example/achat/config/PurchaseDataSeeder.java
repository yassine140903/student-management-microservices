package org.example.achat.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import lombok.extern.slf4j.Slf4j;
import org.example.achat.facture.dto.ProductResponse;
import org.example.achat.facture.entities.DetailFacture;
import org.example.achat.facture.entities.Facture;
import org.example.achat.facture.repositories.FactureRepository;
import org.example.achat.integration.ResilientProductClient;
import org.example.achat.integration.ResilientSupplierClient;
import org.example.achat.integration.SupplierResponse;
import org.example.achat.operateur.entities.Operateur;
import org.example.achat.operateur.repositories.OperateurRepository;
import org.example.achat.reglements.entities.Reglement;
import org.example.achat.reglements.repositories.ReglementRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@Profile("dev")
@Slf4j
public class PurchaseDataSeeder implements ApplicationRunner {

	private final ObjectMapper objectMapper = JsonMapper.builder().build();
	private final FactureRepository invoiceRepository;
	private final OperateurRepository operatorRepository;
	private final ReglementRepository paymentRepository;
	private final ResilientProductClient productClient;
	private final ResilientSupplierClient supplierClient;
	private final boolean enabled;

	public PurchaseDataSeeder(
			FactureRepository invoiceRepository,
			OperateurRepository operatorRepository,
			ReglementRepository paymentRepository,
			ResilientProductClient productClient,
			ResilientSupplierClient supplierClient,
			@Value("${app.seed.enabled:false}") boolean enabled) {
		this.invoiceRepository = invoiceRepository;
		this.operatorRepository = operatorRepository;
		this.paymentRepository = paymentRepository;
		this.productClient = productClient;
		this.supplierClient = supplierClient;
		this.enabled = enabled;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) throws IOException {
		if (!enabled) {
			return;
		}
		seedOperators();
		seedInvoices();
	}

	private void seedOperators() throws IOException {
		List<Operateur> operators = operatorRepository.findAll();
		for (OperatorSeed seed : read("seed/operateurs.json", new TypeReference<List<OperatorSeed>>() {})) {
			if (operators.stream().noneMatch(operator -> operator.getNom().equals(seed.lastName())
					&& operator.getPrenom().equals(seed.firstName()))) {
				Operateur operator = new Operateur();
				operator.setNom(seed.lastName());
				operator.setPrenom(seed.firstName());
				operator.setPassword(seed.password());
				operators.add(operatorRepository.save(operator));
			}
		}
	}

	private void seedInvoices() throws IOException {
		Map<String, SupplierResponse> suppliers = supplierClient.getSuppliers().stream()
				.collect(Collectors.toMap(SupplierResponse::code, Function.identity()));
		Map<String, ProductResponse> products = indexProductsByCode(productClient.getProducts());
		List<Facture> invoices = invoiceRepository.findAll();

		for (InvoiceSeed seed : read("seed/factures.json", new TypeReference<List<InvoiceSeed>>() {})) {
			SupplierResponse supplier = suppliers.get(seed.supplierCode());
			if (supplier == null) {
				throw new IllegalStateException("Seed supplier not found: " + seed.supplierCode());
			}
			Date invoiceDate = date(seed.date());
			if (invoices.stream().anyMatch(invoice -> supplier.idFournisseur().equals(invoice.getFournisseurId())
					&& invoiceDate.equals(invoice.getDateCreationFacture())
					&& invoice.getMontantFacture() == seed.amount())) {
				continue;
			}

			Facture invoice = new Facture();
			invoice.setFournisseurId(supplier.idFournisseur());
			invoice.setDateCreationFacture(invoiceDate);
			invoice.setDateDerniereModificationFacture(invoiceDate);
			invoice.setArchivee(false);
			invoice.setMontantFacture(seed.amount());
			invoice.setMontantRemise(seed.discount());

			var details = new HashSet<DetailFacture>();
			for (DetailSeed detailSeed : seed.details()) {
				ProductResponse product = products.get(detailSeed.productCode());
				if (product == null) {
					throw new IllegalStateException("Seed product not found: " + detailSeed.productCode());
				}
				DetailFacture detail = new DetailFacture();
				detail.setProduitId(product.idProduit());
				detail.setProduit(product);
				detail.setQteCommandee(detailSeed.quantity());
				detail.setPrixTotalDetail(detailSeed.total());
				detail.setPourcentageRemise(detailSeed.discountPercentage());
				detail.setMontantRemise(detailSeed.discountAmount());
				detail.setFacture(invoice);
				details.add(detail);
			}
			invoice.setDetailsFacture(details);
			invoice = invoiceRepository.save(invoice);

			for (PaymentSeed paymentSeed : seed.payments()) {
				Reglement payment = new Reglement();
				payment.setMontantPaye(paymentSeed.paid());
				payment.setMontantRestant(paymentSeed.remaining());
				payment.setPayee(paymentSeed.paidStatus());
				payment.setDateReglement(date(paymentSeed.date()));
				payment.setFacture(invoice);
				paymentRepository.save(payment);
			}
			invoices.add(invoice);
		}
	}

	static Map<String, ProductResponse> indexProductsByCode(List<ProductResponse> products) {
		return products.stream().collect(Collectors.toMap(
				ProductResponse::codeProduit,
				Function.identity(),
				(existing, duplicate) -> {
					ProductResponse selected = Long.compare(existing.idProduit(), duplicate.idProduit()) <= 0
							? existing
							: duplicate;
					log.warn("Duplicate product code {} found for ids {} and {}; using id {} for seed data",
							selected.codeProduit(), existing.idProduit(), duplicate.idProduit(), selected.idProduit());
					return selected;
				}));
	}

	private Date date(String value) {
		try {
			return new SimpleDateFormat("yyyy-MM-dd").parse(value);
		} catch (ParseException exception) {
			throw new IllegalStateException("Invalid seed date: " + value, exception);
		}
	}

	private <T> T read(String path, TypeReference<T> type) throws IOException {
		try (InputStream input = new ClassPathResource(path).getInputStream()) {
			return objectMapper.readValue(input, type);
		}
	}

	private record OperatorSeed(String lastName, String firstName, String password) {}
	private record InvoiceSeed(
			String supplierCode,
			String date,
			float amount,
			float discount,
			List<DetailSeed> details,
			List<PaymentSeed> payments) {}
	private record DetailSeed(
			String productCode,
			Integer quantity,
			float total,
			Integer discountPercentage,
			float discountAmount) {}
	private record PaymentSeed(float paid, float remaining, boolean paidStatus, String date) {}
}
