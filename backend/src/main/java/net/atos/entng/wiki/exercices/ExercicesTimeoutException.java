package net.atos.entng.wiki.exercices;

/**
 * No reply in time to one request: the service may be overloaded or the request long (an
 * import). Whether the next requests are worth sending is up to the caller.
 */
public class ExercicesTimeoutException extends RuntimeException {

	public ExercicesTimeoutException(final String message, final Throwable cause) {
		super(message, cause);
	}
}
