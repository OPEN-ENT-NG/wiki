package net.atos.entng.wiki.exercices;

import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.logging.Logger;
import io.vertx.core.logging.LoggerFactory;
import org.entcore.broker.api.ENTBrokerListener;
import org.entcore.broker.api.utils.BrokerProxyUtils;

import java.util.concurrent.Callable;

/**
 * Listens to {@code wiki.exercices.rights}.
 * <p>
 * The subject is not in the broker module's contracts: it is registered at runtime
 * ({@link BrokerSubjectRegistration}); the broker then forwards each NATS request to the event
 * bus address of the same name, where {@link BrokerProxyUtils} decodes it and replies with a
 * {@code NATSResponseDTO} ({@code {"response": …, "err": null, …}}), as entcore's own listeners
 * (e.g. {@code directory.users.get.byids}).
 * </p>
 */
public class ExercicesHostBrokerListenerImpl implements ExercicesHostBrokerListener, ENTBrokerListener {
	private static final Logger log = LoggerFactory.getLogger(ExercicesHostBrokerListenerImpl.class);
	private static final long RETRY_DELAY = 3000L;
	private static final long RENEW_PERIOD = 10000L;

	private final Vertx vertx;
	private final ExercicesHostService service;
	private BrokerSubjectRegistration registration;
	private Callable<Void> unregisterConsumers;

	public ExercicesHostBrokerListenerImpl(final Vertx vertx, final ExercicesHostService service) {
		this.vertx = vertx;
		this.service = service;
	}

	@Override
	public Future<ExercicesRightsResponse> getRights(final ExercicesRightsRequest request) {
		return service.rights(request).onFailure(e -> log.error("Could not compute exercise rights on wiki "
				+ (request == null ? null : request.getResourceId()), e));
	}

	@Override
	public Future<Void> start() {
		try {
			unregisterConsumers = BrokerProxyUtils.addBrokerProxy(this, vertx);
		} catch (Exception e) {
			log.error("Could not listen to " + RIGHTS_SUBJECT, e);
			return Future.failedFuture(e);
		}
		registration = new BrokerSubjectRegistration(vertx, RIGHTS_SUBJECT, RETRY_DELAY, RENEW_PERIOD);
		registration.start();
		return Future.succeededFuture();
	}

	@Override
	public Future<Void> stop() {
		if (registration != null) {
			registration.stop();
			registration = null;
		}
		if (unregisterConsumers != null) {
			try {
				unregisterConsumers.call();
			} catch (Exception e) {
				log.warn("Could not stop listening to " + RIGHTS_SUBJECT, e);
			}
			unregisterConsumers = null;
		}
		return Future.succeededFuture();
	}
}
