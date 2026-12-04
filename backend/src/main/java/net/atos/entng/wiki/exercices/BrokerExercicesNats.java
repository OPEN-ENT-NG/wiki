package net.atos.entng.wiki.exercices;

import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.eventbus.DeliveryOptions;
import io.vertx.core.json.DecodeException;
import io.vertx.core.json.JsonObject;

import java.nio.charset.StandardCharsets;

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
				.recover(e -> Future.failedFuture(new ExercicesUnavailableException(
						subject + ": no answer (" + e.getMessage() + ")", e)))
				.compose(reply -> parseReply(subject, reply.body()));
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
