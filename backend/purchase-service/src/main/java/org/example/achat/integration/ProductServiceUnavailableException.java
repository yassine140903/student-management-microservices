package org.example.achat.integration;

public class ProductServiceUnavailableException extends RuntimeException {

	public ProductServiceUnavailableException(Throwable cause) {
		super("Product service is temporarily unavailable", cause);
	}
}
