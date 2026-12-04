package org.example.achat.integration;

public class SupplierNotFoundException extends RuntimeException {

	public SupplierNotFoundException(Long supplierId, Throwable cause) {
		super("Supplier not found with id: " + supplierId, cause);
	}
}
