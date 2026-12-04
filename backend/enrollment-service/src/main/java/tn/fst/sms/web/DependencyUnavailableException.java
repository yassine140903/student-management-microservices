package tn.fst.sms.web;

/**
 * Another service could not answer (down, too slow, broken answer, circuit open) after the retries:
 * answered as 503. Nothing has been saved when a write fails with it.
 */
public class DependencyUnavailableException extends RuntimeException {

	private final String service;

	public DependencyUnavailableException(String service, Throwable cause) {
		super(service + " is temporarily unavailable", cause);
		this.service = service;
	}

	public String getService() {
		return service;
	}
}
