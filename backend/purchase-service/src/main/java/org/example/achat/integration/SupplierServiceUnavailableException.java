package org.example.achat.integration;

public class SupplierServiceUnavailableException extends RuntimeException {

	public SupplierServiceUnavailableException(Throwable cause) {
		super("Supplier service is temporarily unavailable", cause);
	}
}
