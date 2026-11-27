package net.atos.entng.wiki.h5p;

import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.logging.Logger;
import io.vertx.core.logging.LoggerFactory;
import org.entcore.broker.api.ENTBrokerListener;
import org.entcore.broker.api.utils.BrokerProxyUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;

/**
 * Listens to {@code wiki.h5p.rights} and {@code wiki.h5p.readers}.
 * <p>
 * The subjects are not in the broker module's contracts: they are registered at runtime
 * ({@link BrokerSubjectRegistration}); the broker then forwards each NATS request to the event
 * bus address of the same name, where {@link BrokerProxyUtils} decodes it and replies with a
 * {@code NATSResponseDTO} ({@code {"response": …, "err": null, …}}), as entcore's own listeners
 * (e.g. {@code directory.users.get.byids}).
 * </p>
 */
public class H5PHostBrokerListenerImpl implements H5PHostBrokerListener, ENTBrokerListener {
	private static final Logger log = LoggerFactory.getLogger(H5PHostBrokerListenerImpl.class);
	private static final long RETRY_DELAY = 3000L;
	private static final long RENEW_PERIOD = 10000L;

	private final Vertx vertx;
	private final H5PHostService service;
	private final List<BrokerSubjectRegistration> registrations = new ArrayList<>();
	private Callable<Void> unregisterConsumers;

	public H5PHostBrokerListenerImpl(final Vertx vertx, final H5PHostService service) {
		this.vertx = vertx;
		this.service = service;
	}

	@Override
	public Future<H5PRightsResponse> getRights(final H5PRightsRequest request) {
		return service.rights(request).onFailure(e -> log.error("Could not compute H5P rights for wiki "
				+ (request == null ? null : request.getWikiId()), e));
	}

	@Override
	public Future<H5PReadersResponse> getReaders(final H5PReadersRequest request) {
		return service.readers(request).onFailure(e -> log.error("Could not compute H5P readers for wiki "
				+ (request == null ? null : request.getWikiId()), e));
	}

	@Override
	public Future<Void> start() {
		try {
			unregisterConsumers = BrokerProxyUtils.addBrokerProxy(this, vertx);
		} catch (Exception e) {
			log.error("Could not listen to the H5P subjects", e);
			return Future.failedFuture(e);
		}
		for (final String subject : Arrays.asList(RIGHTS_SUBJECT, READERS_SUBJECT)) {
			final BrokerSubjectRegistration registration =
					new BrokerSubjectRegistration(vertx, subject, RETRY_DELAY, RENEW_PERIOD);
			registrations.add(registration);
			registration.start();
		}
		return Future.succeededFuture();
	}

	@Override
	public Future<Void> stop() {
		registrations.forEach(BrokerSubjectRegistration::stop);
		registrations.clear();
		if (unregisterConsumers != null) {
			try {
				unregisterConsumers.call();
			} catch (Exception e) {
				log.warn("Could not stop listening to the H5P subjects", e);
			}
			unregisterConsumers = null;
		}
		return Future.succeededFuture();
	}
}
