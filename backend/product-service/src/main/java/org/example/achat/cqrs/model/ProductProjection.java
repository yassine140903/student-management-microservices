package org.example.achat.cqrs.model;

import jakarta.persistence.EntityNotFoundException;
import org.axonframework.eventhandling.EventHandler;
import org.axonframework.queryhandling.QueryHandler;
import org.example.achat.cqrs.events.ProductCreatedEvent;
import org.example.achat.cqrs.events.ProductUpdatedEvent;
import org.example.achat.cqrs.queries.FindProductQuery;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ProductProjection {

	private final ProductViewRepository repository;

	public ProductProjection(ProductViewRepository repository) {
		this.repository = repository;
	}

	@EventHandler
	@Transactional
	public void on(ProductCreatedEvent event) {
		repository.save(new ProductView(
				event.getProductId(),
				event.getCodeProduit(),
				event.getLibelleProduit(),
				event.getPrix()));
	}

	@EventHandler
	@Transactional
	public void on(ProductUpdatedEvent event) {
		ProductView view = repository.findById(event.getProductId())
				.orElseThrow(() -> new EntityNotFoundException(
						"CQRS product not found with id: " + event.getProductId()));
		view.update(event.getCodeProduit(), event.getLibelleProduit(), event.getPrix());
		repository.save(view);
	}

	@QueryHandler
	public ProductView handle(FindProductQuery query) {
		return repository.findById(query.getProductId())
				.orElseThrow(() -> new EntityNotFoundException(
						"CQRS product not found with id: " + query.getProductId()));
	}
}
