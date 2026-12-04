package net.atos.entng.wiki.exercices;

import io.vertx.core.Future;
import io.vertx.core.json.JsonObject;

/** Requests of the wiki to the Exercices service, in request-reply over NATS. */
public interface ExercicesNats {

	/**
	 * @param subject NATS subject
	 * @param message JSON payload, sent as is
	 * @param timeout milliseconds to wait for the reply
	 * @return the reply, out of its envelope when it has one; fails with
	 * {@link ExercicesUnavailableException} when the broker or the service does not answer,
	 * with another exception when the service answers with an error
	 */
	Future<JsonObject> request(String subject, JsonObject message, long timeout);
}
