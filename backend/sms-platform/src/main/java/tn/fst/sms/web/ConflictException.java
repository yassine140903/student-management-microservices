package tn.fst.sms.web;

/** The request clashes with the current data (duplicate value, resource still in use): answered as 409. */
public abstract class ConflictException extends RuntimeException {

	protected ConflictException(String message) {
		super(message);
	}
}
