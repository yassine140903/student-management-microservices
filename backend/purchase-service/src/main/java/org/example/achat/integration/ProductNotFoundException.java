package org.example.achat.integration;

public class ProductNotFoundException extends RuntimeException {

	public ProductNotFoundException(Long productId, Throwable cause) {
		super("Product not found with id: " + productId, cause);
	}
}
