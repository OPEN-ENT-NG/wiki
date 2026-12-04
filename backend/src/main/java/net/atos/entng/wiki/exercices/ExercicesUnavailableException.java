package net.atos.entng.wiki.exercices;

/**
 * Nobody to answer: no broker module on the event bus, or no Exercices service on NATS (no
 * responders). The next requests would fail the same way.
 */
public class ExercicesUnavailableException extends RuntimeException {

	public ExercicesUnavailableException(final String message, final Throwable cause) {
		super(message, cause);
	}
}
