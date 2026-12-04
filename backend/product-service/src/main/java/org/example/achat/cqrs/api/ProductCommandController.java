package org.example.achat.cqrs.api;

import org.axonframework.commandhandling.gateway.CommandGateway;
import org.axonframework.queryhandling.QueryGateway;
import org.example.achat.cqrs.commands.CreateProductCommand;
import org.example.achat.cqrs.commands.UpdateProductCommand;
import org.example.achat.cqrs.model.ProductView;
import org.example.achat.cqrs.queries.FindProductQuery;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/cqrs/produits")
public class ProductCommandController {

	private final CommandGateway commandGateway;
	private final QueryGateway queryGateway;

	public ProductCommandController(CommandGateway commandGateway, QueryGateway queryGateway) {
		this.commandGateway = commandGateway;
		this.queryGateway = queryGateway;
	}

	@PostMapping
	public ResponseEntity<String> create(@Valid @RequestBody ProductCommandRequest request) {
		String productId = UUID.randomUUID().toString();
		commandGateway.sendAndWait(new CreateProductCommand(
				productId,
				request.codeProduit(),
				request.libelleProduit(),
				request.prix()));
		return ResponseEntity.accepted().body(productId);
	}

	@PutMapping("/{productId}")
	public ResponseEntity<Void> update(
			@PathVariable String productId,
			@Valid @RequestBody ProductCommandRequest request) {
		commandGateway.sendAndWait(new UpdateProductCommand(
				productId,
				request.codeProduit(),
				request.libelleProduit(),
				request.prix()));
		return ResponseEntity.accepted().build();
	}

	@GetMapping("/{productId}")
	public CompletableFuture<ProductView> find(@PathVariable String productId) {
		return queryGateway.query(new FindProductQuery(productId), ProductView.class);
	}
}
