package org.example.achat.facture.controllers;

import jakarta.persistence.EntityNotFoundException;
import org.example.achat.integration.ProductNotFoundException;
import org.example.achat.integration.ProductServiceUnavailableException;
import org.example.achat.integration.SupplierNotFoundException;
import org.example.achat.integration.SupplierServiceUnavailableException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class FactureExceptionHandler {

	@ExceptionHandler(EntityNotFoundException.class)
	public ProblemDetail handleNotFound(EntityNotFoundException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
	}

	@ExceptionHandler(IllegalArgumentException.class)
	public ProblemDetail handleInvalidRequest(IllegalArgumentException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
	}

	@ExceptionHandler(ProductNotFoundException.class)
	public ProblemDetail handleProductNotFound(ProductNotFoundException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
	}

	@ExceptionHandler(ProductServiceUnavailableException.class)
	public ProblemDetail handleProductServiceUnavailable(ProductServiceUnavailableException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage());
	}

	@ExceptionHandler(SupplierNotFoundException.class)
	public ProblemDetail handleSupplierNotFound(SupplierNotFoundException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
	}

	@ExceptionHandler(SupplierServiceUnavailableException.class)
	public ProblemDetail handleSupplierServiceUnavailable(SupplierServiceUnavailableException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage());
	}
}
