package org.example.achat.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.example.achat.produit.entities.CategorieProduit;
import org.example.achat.produit.entities.Produit;
import org.example.achat.produit.repositories.CategorieProduitRepository;
import org.example.achat.produit.repositories.ProduitRepository;
import org.example.achat.stock.entities.Stock;
import org.example.achat.stock.repositories.StockRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.util.Date;
import java.util.List;

@Component
@Profile("dev")
public class CatalogDataSeeder implements ApplicationRunner {

	private final ObjectMapper objectMapper = JsonMapper.builder().build();
	private final StockRepository stockRepository;
	private final CategorieProduitRepository categoryRepository;
	private final ProduitRepository productRepository;
	private final boolean enabled;

	public CatalogDataSeeder(
			StockRepository stockRepository,
			CategorieProduitRepository categoryRepository,
			ProduitRepository productRepository,
			@Value("${app.seed.enabled:false}") boolean enabled) {
		this.stockRepository = stockRepository;
		this.categoryRepository = categoryRepository;
		this.productRepository = productRepository;
		this.enabled = enabled;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) throws IOException {
		if (!enabled) {
			return;
		}
		seedStocks();
		seedCategories();
		seedProducts();
	}

	private void seedStocks() throws IOException {
		List<Stock> stocks = stockRepository.findAll();
		for (StockSeed seed : read("seed/stocks.json", new TypeReference<List<StockSeed>>() {})) {
			if (stocks.stream().noneMatch(stock -> stock.getLibelleStock().equals(seed.label()))) {
				Stock stock = new Stock();
				stock.setLibelleStock(seed.label());
				stock.setQte(seed.quantity());
				stock.setQteMin(seed.minimumQuantity());
				stocks.add(stockRepository.save(stock));
			}
		}
	}

	private void seedCategories() throws IOException {
		List<CategorieProduit> categories = categoryRepository.findAll();
		for (CategorySeed seed : read("seed/categories.json", new TypeReference<List<CategorySeed>>() {})) {
			if (categories.stream().noneMatch(category -> category.getCodeCategorie().equals(seed.code()))) {
				CategorieProduit category = new CategorieProduit();
				category.setCodeCategorie(seed.code());
				category.setLibelleCategorie(seed.label());
				categories.add(categoryRepository.save(category));
			}
		}
	}

	private void seedProducts() throws IOException {
		List<Stock> stocks = stockRepository.findAll();
		List<CategorieProduit> categories = categoryRepository.findAll();
		List<Produit> products = productRepository.findAll();
		for (ProductSeed seed : read("seed/products.json", new TypeReference<List<ProductSeed>>() {})) {
			if (products.stream().anyMatch(product -> product.getCodeProduit().equals(seed.code()))) {
				continue;
			}
			Stock stock = stocks.stream()
					.filter(candidate -> candidate.getLibelleStock().equals(seed.stockLabel()))
					.findFirst()
					.orElseThrow(() -> new IllegalStateException("Seed stock not found: " + seed.stockLabel()));
			CategorieProduit category = categories.stream()
					.filter(candidate -> candidate.getCodeCategorie().equals(seed.categoryCode()))
					.findFirst()
					.orElseThrow(() -> new IllegalStateException(
							"Seed category not found: " + seed.categoryCode()));

			Produit product = new Produit();
			product.setCodeProduit(seed.code());
			product.setLibelleProduit(seed.label());
			product.setPrix(seed.price());
			product.setDateCreation(new Date());
			product.setDateDerniereModification(new Date());
			product.setStock(stock);
			product.setCategorieProduit(category);
			products.add(productRepository.save(product));
		}
	}

	private <T> T read(String path, TypeReference<T> type) throws IOException {
		try (InputStream input = new ClassPathResource(path).getInputStream()) {
			return objectMapper.readValue(input, type);
		}
	}

	private record StockSeed(String label, Integer quantity, Integer minimumQuantity) {}
	private record CategorySeed(String code, String label) {}
	private record ProductSeed(String code, String label, float price, String stockLabel, String categoryCode) {}
}
