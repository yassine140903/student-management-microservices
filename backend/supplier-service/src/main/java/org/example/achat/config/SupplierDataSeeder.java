package org.example.achat.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.example.achat.fournisseurs.entities.CategorieFournisseur;
import org.example.achat.fournisseurs.entities.DetailFournisseur;
import org.example.achat.fournisseurs.entities.Fournisseur;
import org.example.achat.fournisseurs.entities.SecteurActivite;
import org.example.achat.fournisseurs.repositories.FournisseurRepository;
import org.example.achat.fournisseurs.repositories.SecteurActiviteRepository;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Component
@Profile("dev")
public class SupplierDataSeeder implements ApplicationRunner {

	private final ObjectMapper objectMapper = JsonMapper.builder().build();
	private final SecteurActiviteRepository sectorRepository;
	private final FournisseurRepository supplierRepository;
	private final boolean enabled;

	public SupplierDataSeeder(
			SecteurActiviteRepository sectorRepository,
			FournisseurRepository supplierRepository,
			@Value("${app.seed.enabled:false}") boolean enabled) {
		this.sectorRepository = sectorRepository;
		this.supplierRepository = supplierRepository;
		this.enabled = enabled;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) throws IOException {
		if (!enabled) {
			return;
		}
		seedSectors();
		seedSuppliers();
	}

	private void seedSectors() throws IOException {
		List<SecteurActivite> sectors = sectorRepository.findAll();
		for (SectorSeed seed : read("seed/secteurs.json", new TypeReference<List<SectorSeed>>() {})) {
			if (sectors.stream().noneMatch(sector -> sector.getCodeSecteurActivite().equals(seed.code()))) {
				SecteurActivite sector = new SecteurActivite();
				sector.setCodeSecteurActivite(seed.code());
				sector.setLibelleSecteurActivite(seed.label());
				sectors.add(sectorRepository.save(sector));
			}
		}
	}

	private void seedSuppliers() throws IOException {
		List<SecteurActivite> sectors = sectorRepository.findAll();
		List<Fournisseur> suppliers = supplierRepository.findAll();
		for (SupplierSeed seed : read("seed/fournisseurs.json", new TypeReference<List<SupplierSeed>>() {})) {
			if (suppliers.stream().anyMatch(supplier -> supplier.getCode().equals(seed.code()))) {
				continue;
			}

			DetailFournisseur detail = new DetailFournisseur();
			detail.setEmail(seed.email());
			detail.setDateDebutCollaboration(date(seed.startDate()));
			detail.setAdresse(seed.address());
			detail.setMatricule(seed.registrationNumber());

			Set<SecteurActivite> matchingSectors = sectors.stream()
					.filter(sector -> seed.sectorCodes().contains(sector.getCodeSecteurActivite()))
					.collect(java.util.stream.Collectors.toSet());
			Fournisseur supplier = new Fournisseur();
			supplier.setCode(seed.code());
			supplier.setLibelle(seed.label());
			supplier.setCategorieFournisseur(CategorieFournisseur.valueOf(seed.category()));
			supplier.setSecteurActivites(new HashSet<>(matchingSectors));
			supplier.setDetailFournisseur(detail);
			detail.setFournisseur(supplier);
			suppliers.add(supplierRepository.save(supplier));
		}
	}

	private java.util.Date date(String value) {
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

	private record SectorSeed(String code, String label) {}
	private record SupplierSeed(
			String code,
			String label,
			String category,
			String email,
			String startDate,
			String address,
			String registrationNumber,
			List<String> sectorCodes) {}
}
