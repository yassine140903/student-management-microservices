package tn.fst.sms.web;

/** The body refers to something that does not exist (for example an unknown department id): answered as 400. */
public abstract class BadRequestException extends RuntimeException {

	protected BadRequestException(String message) {
		super(message);
	}
}
