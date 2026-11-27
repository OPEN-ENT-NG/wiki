package net.atos.entng.wiki.h5p;

import io.vertx.core.Future;
import org.entcore.broker.api.BrokerListener;

/**
 * Requests of the H5P service (edifice-h5p) to the wiki, which hosts the activities and owns
 * every right on them. Proxied from NATS to the event bus by the broker module.
 */
public interface H5PHostBrokerListener {
	String RIGHTS_SUBJECT = "wiki.h5p.rights";
	String READERS_SUBJECT = "wiki.h5p.readers";

	@BrokerListener(subject = RIGHTS_SUBJECT, proxy = true,
			description = "Rights of a user on the wiki page holding H5P activities")
	Future<H5PRightsResponse> getRights(H5PRightsRequest request);

	@BrokerListener(subject = READERS_SUBJECT, proxy = true,
			description = "Users who can still read the wiki page holding H5P activities")
	Future<H5PReadersResponse> getReaders(H5PReadersRequest request);
}
