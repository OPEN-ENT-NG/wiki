package net.atos.entng.wiki.exercices;

import io.vertx.core.Vertx;
import io.vertx.core.eventbus.ReplyException;
import io.vertx.core.eventbus.ReplyFailure;
import io.vertx.core.json.JsonObject;
import io.vertx.core.logging.Logger;
import io.vertx.core.logging.LoggerFactory;

/**
 * Asks the broker module to proxy a NATS subject that is not in its static contracts to the
 * event bus address of the same name ({@code broker.add}), as the generated listeners of
 * edifice-wiki-generator do: retried until the broker module is up, then renewed periodically
 * so that a restarted broker subscribes again.
 * <p>
 * The broker module records the subject before subscribing to it, and replies
 * {@code {"ok": false, "error": …}} when the subscription fails (NATS not ready): later
 * requests would then answer "already listening". A refused registration is therefore
 * withdrawn ({@code broker.remove}) and tried again, until the broker replies
 * {@code {"ok": true}}.
 * </p>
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
		cancelTimer();
		vertx.eventBus().request(REMOVE_ADDRESS, subject)
				.onFailure(e -> log.debug("Could not unregister subject " + subject + ": " + e.getMessage()));
	}

	private void register() {
		vertx.eventBus().<Object>request(ADD_ADDRESS, subject).onComplete(ar -> {
			if (stopped) {
				return;
			}
			if (ar.succeeded() && isOk(ar.result().body())) {
				log.info("Broker now proxies subject " + subject);
				timerId = vertx.setPeriodic(renewPeriod, id -> vertx.eventBus().publish(ADD_ADDRESS, subject));
				return;
			}
			if (ar.succeeded()) {
				// recorded but not subscribed: withdrawn, so that the next request subscribes again
				log.warn("Broker could not subscribe to subject " + subject + ", retrying: " + errorOf(ar.result().body()));
				vertx.eventBus().publish(REMOVE_ADDRESS, subject);
			} else if (isNoHandlers(ar.cause())) {
				log.warn("Broker module not started yet, subject " + subject + " registered later");
			} else {
				log.error("Could not register subject " + subject + ", retrying", ar.cause());
			}
			timerId = vertx.setTimer(retryDelay, id -> register());
		});
	}

	private void cancelTimer() {
		if (timerId >= 0) {
			vertx.cancelTimer(timerId);
			timerId = -1;
		}
	}

	/** Only an explicit {@code {"ok": true}} is a subscription. */
	private static boolean isOk(final Object body) {
		return body instanceof JsonObject && Boolean.TRUE.equals(((JsonObject) body).getValue("ok"));
	}

	private static String errorOf(final Object body) {
		return body instanceof JsonObject ? ((JsonObject) body).getString("error", "no reason") : String.valueOf(body);
	}

	private static boolean isNoHandlers(final Throwable cause) {
		return cause instanceof ReplyException && ((ReplyException) cause).failureType() == ReplyFailure.NO_HANDLERS;
	}
}
