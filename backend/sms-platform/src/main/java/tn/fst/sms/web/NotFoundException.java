package tn.fst.sms.web;

/** A requested resource does not exist: answered as 404 by {@link ApiExceptionHandler}. */
public abstract class NotFoundException extends RuntimeException {

	protected NotFoundException(String message) {
		super(message);
	}

	protected NotFoundException(String message, Throwable cause) {
		super(message, cause);
	}
}
