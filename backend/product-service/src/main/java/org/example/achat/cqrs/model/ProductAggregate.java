package org.example.achat.cqrs.model;

import org.axonframework.commandhandling.CommandHandler;
import org.axonframework.eventsourcing.EventSourcingHandler;
import org.axonframework.modelling.command.AggregateIdentifier;
import org.axonframework.spring.stereotype.Aggregate;
import org.example.achat.cqrs.commands.CreateProductCommand;
import org.example.achat.cqrs.commands.UpdateProductCommand;
import org.example.achat.cqrs.events.ProductCreatedEvent;
import org.example.achat.cqrs.events.ProductUpdatedEvent;

import static org.axonframework.modelling.command.AggregateLifecycle.apply;

@Aggregate
public class ProductAggregate {

	@AggregateIdentifier
	private String productId;
	private String codeProduit;
	private String libelleProduit;
	private float prix;

	protected ProductAggregate() {
	}

	@CommandHandler
	public ProductAggregate(CreateProductCommand command) {
		apply(new ProductCreatedEvent(
				command.getProductId(),
				command.getCodeProduit(),
				command.getLibelleProduit(),
				command.getPrix()));
	}

	@CommandHandler
	public void handle(UpdateProductCommand command) {
		apply(new ProductUpdatedEvent(
				command.getProductId(),
				command.getCodeProduit(),
				command.getLibelleProduit(),
				command.getPrix()));
	}

	@EventSourcingHandler
	public void on(ProductCreatedEvent event) {
		productId = event.getProductId();
		codeProduit = event.getCodeProduit();
		libelleProduit = event.getLibelleProduit();
		prix = event.getPrix();
	}

	@EventSourcingHandler
	public void on(ProductUpdatedEvent event) {
		codeProduit = event.getCodeProduit();
		libelleProduit = event.getLibelleProduit();
		prix = event.getPrix();
	}
}
