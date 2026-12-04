package net.atos.entng.wiki.exercices;

import io.vertx.core.Future;
import org.entcore.broker.api.BrokerListener;

/**
 * Requests of the Exercices service to the wiki, which hosts the exercises and owns every
 * right on them. Proxied from NATS to the event bus by the broker module.
 */
public interface ExercicesHostBrokerListener {
	String RIGHTS_SUBJECT = "wiki.exercices.rights";

	@BrokerListener(subject = RIGHTS_SUBJECT, proxy = true,
			description = "Rights of a user on the wiki hosting exercises")
	Future<ExercicesRightsResponse> getRights(ExercicesRightsRequest request);
}
