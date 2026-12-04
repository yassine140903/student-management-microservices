package org.example.achat.facture.services;

import jakarta.persistence.EntityNotFoundException;
import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;
import org.example.achat.facture.dto.ProductResponse;
import org.example.achat.facture.entities.DetailFacture;
import org.example.achat.facture.entities.Facture;
import org.example.achat.facture.repositories.FactureRepository;
import org.example.achat.integration.ProductServiceUnavailableException;
import org.example.achat.integration.ResilientProductClient;
import org.example.achat.integration.ResilientSupplierClient;
import org.example.achat.operateur.entities.Operateur;
import org.example.achat.operateur.exceptions.OperateurNotFoundException;
import org.example.achat.operateur.repositories.OperateurRepository;
import org.example.achat.reglements.services.ReglementServiceImpl;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@Slf4j
@Transactional
public class FactureServiceImpl implements IFactureService {

	private final FactureRepository factureRepository;
	private final OperateurRepository operateurRepository;
	private final ResilientProductClient productClient;
	private final ResilientSupplierClient supplierClient;
	private final ReglementServiceImpl reglementService;

	public FactureServiceImpl(
			FactureRepository factureRepository,
			OperateurRepository operateurRepository,
			ResilientProductClient productClient,
			ResilientSupplierClient supplierClient,
			ReglementServiceImpl reglementService) {
		this.factureRepository = factureRepository;
		this.operateurRepository = operateurRepository;
		this.productClient = productClient;
		this.supplierClient = supplierClient;
		this.reglementService = reglementService;
	}

	@Override
	public List<Facture> retrieveAllFactures() {
		return factureRepository.findAll().stream()
				.map(this::enrichProductDetails)
				.toList();
	}

	@Override
	public Facture addFacture(Facture facture) {
		if (facture.getFournisseurId() != null) {
			supplierClient.getSupplier(facture.getFournisseurId());
		}

		float total = 0;
		float discount = 0;
		if (facture.getDetailsFacture() != null) {
			for (DetailFacture detail : facture.getDetailsFacture()) {
				if (detail.getProduitId() == null) {
					throw new IllegalArgumentException("Each invoice detail must include a product id");
				}
				ProductResponse product = productClient.getProduct(detail.getProduitId());
				detail.setProduitId(product.idProduit());
				detail.setProduit(product);
				detail.setFacture(facture);

				float lineAmount = detail.getQteCommandee() * product.prix();
				float lineDiscount = lineAmount * detail.getPourcentageRemise() / 100;
				detail.setMontantRemise(lineDiscount);
				detail.setPrixTotalDetail(lineAmount - lineDiscount);
				total += lineAmount - lineDiscount;
				discount += lineDiscount;
			}
		}

		facture.setMontantFacture(total);
		facture.setMontantRemise(discount);
		return factureRepository.save(facture);
	}

	@Override
	public void cancelFacture(Long factureId) {
		Facture facture = factureRepository.findById(factureId)
				.orElseThrow(() -> new EntityNotFoundException("Facture not found with id: " + factureId));
		facture.setArchivee(true);
		factureRepository.save(facture);
	}

	@Override
	public Facture retrieveFacture(Long factureId) {
		return factureRepository.findById(factureId)
				.map(this::enrichProductDetails)
				.orElse(null);
	}

	@Override
	public List<Facture> getFacturesByFournisseur(Long supplierId) {
		supplierClient.getSupplier(supplierId);
		return factureRepository.findByFournisseurId(supplierId).stream()
				.map(this::enrichProductDetails)
				.toList();
	}

	@Override
	public void assignOperateurToFacture(Long operatorId, Long invoiceId) {
		Facture facture = factureRepository.findById(invoiceId)
				.orElseThrow(() -> new EntityNotFoundException("Facture not found with id: " + invoiceId));
		Operateur operateur = operateurRepository.findById(operatorId)
				.orElseThrow(() -> new OperateurNotFoundException(operatorId));
		if (operateur.getFactures() == null) {
			operateur.setFactures(new HashSet<>());
		}
		operateur.getFactures().add(facture);
		operateurRepository.save(operateur);
	}

	@Override
	public float pourcentageRecouvrement(Date startDate, Date endDate) {
		float totalInvoices = factureRepository.getTotalFacturesEntreDeuxDates(startDate, endDate);
		float totalRevenue = reglementService.getRevenueBetweenDates(startDate, endDate);
		if (totalInvoices == 0) {
			return 0;
		}
		return totalRevenue / totalInvoices * 100;
	}

	/**
	 * Adds product data to each invoice line. Reads degrade instead of failing: if product-service
	 * cannot answer (after retries / with the circuit open), the invoice is still returned, without
	 * product details and with {@code degraded = true}. Creating an invoice never degrades: it needs
	 * the real product price, so it fails with 503 instead.
	 */
	private Facture enrichProductDetails(Facture facture) {
		Set<DetailFacture> details = facture.getDetailsFacture();
		if (details != null) {
			for (DetailFacture detail : details) {
				if (detail.getProduitId() != null) {
					try {
						detail.setProduit(productClient.getProduct(detail.getProduitId()));
					} catch (ProductServiceUnavailableException e) {
						detail.setProduit(null);
						facture.setDegraded(true);
					}
				}
			}
		}
		return facture;
	}
}
