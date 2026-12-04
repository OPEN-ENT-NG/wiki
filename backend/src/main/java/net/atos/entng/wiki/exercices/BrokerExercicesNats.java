package net.atos.entng.wiki.exercices;

import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.eventbus.DeliveryOptions;
import io.vertx.core.eventbus.ReplyException;
import io.vertx.core.eventbus.ReplyFailure;
import io.vertx.core.json.DecodeException;
import io.vertx.core.json.JsonObject;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * {@link ExercicesNats} through the broker module of entcore: the event bus address
 * {@code broker.request} takes {@code {"subject", "message", "timeout"}}, sends the message
 * (a JSON string, as is) on NATS and replies with the raw NATS reply, as a string.
 * <p>
 * The reply of the Exercices service is accepted as is ({@code {"status": …}}) or in an
 * envelope ({@code {"response": {…}, "err": …}}, a {@code NATSResponseDTO} or a NestJS
 * packet): a non-null {@code err} is a failure. An empty reply is a failure too.
 * </p>
 */
public class BrokerExercicesNats implements ExercicesNats {
	static final String BROKER_REQUEST_ADDRESS = "broker.request";
	/** Extra time on the event bus, so that the broker reports its own NATS timeout first. */
	private static final long EVENT_BUS_MARGIN = 1000L;

	private final Vertx vertx;

	public BrokerExercicesNats(final Vertx vertx) {
		this.vertx = vertx;
	}

	@Override
	public Future<JsonObject> request(final String subject, final JsonObject message, final long timeout) {
		final JsonObject body = new JsonObject()
				.put("subject", subject)
				.put("message", message.encode())
				.put("timeout", timeout);
		final DeliveryOptions options = new DeliveryOptions().setSendTimeout(timeout + EVENT_BUS_MARGIN);
		return vertx.eventBus().request(BROKER_REQUEST_ADDRESS, body, options)
				.recover(e -> Future.failedFuture(classify(subject, e)))
				.compose(reply -> parseReply(subject, reply.body()));
	}

	/**
	 * Failure of {@code broker.request}:
	 * <ul>
	 *   <li>no broker module on the event bus, or no responder on NATS:
	 *   {@link ExercicesUnavailableException};</li>
	 *   <li>no reply in time (event bus, or NATS through the broker, which then fails without
	 *   message or with the timeout of the NATS client): {@link ExercicesTimeoutException};</li>
	 *   <li>anything else is an error of this request only.</li>
	 * </ul>
	 */
	static Throwable classify(final String subject, final Throwable e) {
		final String message = e.getMessage() == null ? "" : e.getMessage().toLowerCase(Locale.ROOT);
		if (e instanceof ReplyException) {
			final ReplyFailure failure = ((ReplyException) e).failureType();
			if (failure == ReplyFailure.NO_HANDLERS || message.contains("no responders")) {
				return new ExercicesUnavailableException(subject + ": nobody to answer (" + e.getMessage() + ")", e);
			}
			if (failure == ReplyFailure.TIMEOUT || message.trim().isEmpty() || "null".equals(message.trim())
					|| message.contains("timeout") || message.contains("timed out") || message.contains("in time")) {
				return new ExercicesTimeoutException(subject + ": no reply in time (" + e.getMessage() + ")", e);
			}
		}
		return new IllegalStateException(subject + ": " + e.getMessage(), e);
	}

	/** Raw reply, or {@code {"response": …, "err": …}} envelope; an empty reply is an error. */
	static Future<JsonObject> parseReply(final String subject, final Object body) {
		final String raw = asString(body);
		if (raw == null || raw.trim().isEmpty()) {
			return Future.failedFuture(new IllegalStateException(subject + ": empty reply"));
		}
		final JsonObject json;
		try {
			json = body instanceof JsonObject ? (JsonObject) body : new JsonObject(raw);
		} catch (DecodeException | ClassCastException e) {
			return Future.failedFuture(new IllegalStateException(subject + ": invalid reply"));
		}
		final Object err = json.getValue("err");
		if (err != null) {
			return Future.failedFuture(new IllegalStateException(subject + ": " + (err instanceof JsonObject
					? ((JsonObject) err).getString("message", err.toString()) : err.toString())));
		}
		if (json.containsKey("response")) {
			final Object response = json.getValue("response");
			return response instanceof JsonObject
					? Future.succeededFuture((JsonObject) response)
					: Future.failedFuture(new IllegalStateException(subject + ": empty reply"));
		}
		return Future.succeededFuture(json);
	}

	private static String asString(final Object body) {
		if (body == null) {
			return null;
		}
		if (body instanceof byte[]) {
			return new String((byte[]) body, StandardCharsets.UTF_8);
		}
		if (body instanceof Buffer) {
			return ((Buffer) body).toString(StandardCharsets.UTF_8);
		}
		return body instanceof JsonObject ? ((JsonObject) body).encode() : body.toString();
	}
}
