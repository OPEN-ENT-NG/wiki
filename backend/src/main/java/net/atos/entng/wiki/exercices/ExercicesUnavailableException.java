package net.atos.entng.wiki.exercices;

/**
 * The broker module or the Exercices service did not answer (no handler, timeout, NATS
 * failure): the next requests would most likely fail the same way.
 */
public class ExercicesUnavailableException extends RuntimeException {

	public ExercicesUnavailableException(final String message, final Throwable cause) {
		super(message, cause);
	}
}
