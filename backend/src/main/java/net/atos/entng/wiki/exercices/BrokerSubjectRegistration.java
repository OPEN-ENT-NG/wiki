package net.atos.entng.wiki.exercices;

import io.vertx.core.Vertx;
import io.vertx.core.eventbus.ReplyException;
import io.vertx.core.eventbus.ReplyFailure;
import io.vertx.core.logging.Logger;
import io.vertx.core.logging.LoggerFactory;

/**
 * Asks the broker module to proxy a NATS subject that is not in its static contracts to the
 * event bus address of the same name ({@code broker.add}), as the generated listeners of
 * edifice-wiki-generator do: retried until the broker module is up, then renewed periodically
 * so that a restarted broker subscribes again.
 */
class BrokerSubjectRegistration {
	private static final Logger log = LoggerFactory.getLogger(BrokerSubjectRegistration.class);
	static final String ADD_ADDRESS = "broker.add";
	static final String REMOVE_ADDRESS = "broker.remove";

	private final Vertx vertx;
	private final String subject;
	private final long retryDelay;
	private final long renewPeriod;
	private long timerId = -1;
	private boolean stopped;

	BrokerSubjectRegistration(final Vertx vertx, final String subject, final long retryDelay, final long renewPeriod) {
		this.vertx = vertx;
		this.subject = subject;
		this.retryDelay = retryDelay;
		this.renewPeriod = renewPeriod;
	}

	/** Registers in the background: never delays the module start. */
	void start() {
		stopped = false;
		register();
	}

	void stop() {
		stopped = true;
		if (timerId >= 0) {
			vertx.cancelTimer(timerId);
			timerId = -1;
		}
		vertx.eventBus().request(REMOVE_ADDRESS, subject)
				.onFailure(e -> log.debug("Could not unregister subject " + subject + ": " + e.getMessage()));
	}

	private void register() {
		vertx.eventBus().request(ADD_ADDRESS, subject).onComplete(ar -> {
			if (stopped) {
				return;
			}
			if (ar.succeeded()) {
				log.info("Broker now proxies subject " + subject);
				timerId = vertx.setPeriodic(renewPeriod, id -> vertx.eventBus().publish(ADD_ADDRESS, subject));
			} else {
				if (isNoHandlers(ar.cause())) {
					log.warn("Broker module not started yet, subject " + subject + " registered later");
				} else {
					log.error("Could not register subject " + subject + ", retrying", ar.cause());
				}
				timerId = vertx.setTimer(retryDelay, id -> register());
			}
		});
	}

	private static boolean isNoHandlers(final Throwable cause) {
		return cause instanceof ReplyException && ((ReplyException) cause).failureType() == ReplyFailure.NO_HANDLERS;
	}
}
