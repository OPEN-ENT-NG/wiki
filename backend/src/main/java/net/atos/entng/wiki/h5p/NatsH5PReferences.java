package net.atos.entng.wiki.h5p;

import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.eventbus.DeliveryOptions;
import io.vertx.core.json.DecodeException;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.core.logging.Logger;
import io.vertx.core.logging.LoggerFactory;

import java.util.List;

/**
 * {@link H5PReferences} over NATS, through the broker module ({@code broker.request}), in
 * request-reply.
 * <p>
 * Requests are the raw JSON payload, as the other requests of the wiki to NATS services
 * (edifice-wiki-generator):
 * <ul>
 *   <li>{@code h5p.references.sync}: {@code {"app": "wiki", "resource": wikiId, "sub": pageId,
 *   "contentIds": [...]}}, reply {@code {"updated": n}};</li>
 *   <li>{@code h5p.references.delete}: {@code {"app": "wiki", "resource": wikiId, "sub": pageId}},
 *   without {@code sub} for a whole wiki.</li>
 * </ul>
 * The reply is accepted as is ({@code {"updated": n}}, what edifice-nestjs-core's microservice
 * serializer sends) or wrapped ({@code {"response": {...}, "err": ...}}).
 * </p>
 */
public class NatsH5PReferences implements H5PReferences {
	private static final Logger log = LoggerFactory.getLogger(NatsH5PReferences.class);
	static final String BROKER_REQUEST_ADDRESS = "broker.request";

	private final Vertx vertx;
	private final long timeout;

	/**
	 * @param timeout milliseconds to wait for the H5P service
	 */
	public NatsH5PReferences(final Vertx vertx, final long timeout) {
		this.vertx = vertx;
		this.timeout = timeout;
	}

	@Override
	public Future<Void> sync(final String wikiId, final String pageId, final List<String> contentIds) {
		final JsonObject message = new JsonObject()
				.put("app", APP)
				.put("resource", wikiId)
				.put("sub", pageId)
				.put("contentIds", new JsonArray(contentIds));
		return request(SYNC_SUBJECT, message).map(reply -> {
			log.debug("H5P references of wiki " + wikiId + " page " + pageId + " synchronized: "
					+ contentIds.size() + " activities, updated " + reply.getValue("updated"));
			return (Void) null;
		}).onFailure(e -> log.warn("Could not synchronize the H5P references of wiki " + wikiId
				+ " page " + pageId + ": " + e.getMessage()));
	}

	@Override
	public Future<Void> deletePage(final String wikiId, final String pageId) {
		final JsonObject message = new JsonObject().put("app", APP).put("resource", wikiId).put("sub", pageId);
		return request(DELETE_SUBJECT, message).<Void>mapEmpty()
				.onFailure(e -> log.warn("Could not delete the H5P references of wiki " + wikiId
						+ " page " + pageId + ": " + e.getMessage()));
	}

	@Override
	public Future<Void> deleteWiki(final String wikiId) {
		final JsonObject message = new JsonObject().put("app", APP).put("resource", wikiId);
		return request(DELETE_SUBJECT, message).<Void>mapEmpty()
				.onFailure(e -> log.warn("Could not delete the H5P references of wiki " + wikiId + ": " + e.getMessage()));
	}

	private Future<JsonObject> request(final String subject, final JsonObject message) {
		final JsonObject body = new JsonObject()
				.put("subject", subject)
				.put("message", message.encode())
				.put("timeout", timeout);
		final DeliveryOptions options = new DeliveryOptions().setSendTimeout(timeout + 1000L);
		return vertx.eventBus().request(BROKER_REQUEST_ADDRESS, body, options)
				.compose(reply -> parseReply(reply.body()));
	}

	/** Raw reply, or {@code {"response": …, "err": …}} envelope; an empty reply is an error. */
	static Future<JsonObject> parseReply(final Object body) {
		if (body == null || body.toString().trim().isEmpty()) {
			return Future.failedFuture("empty reply");
		}
		final JsonObject json;
		try {
			json = body instanceof JsonObject ? (JsonObject) body : new JsonObject(body.toString());
		} catch (DecodeException e) {
			return Future.failedFuture("invalid reply: " + e.getMessage());
		}
		final Object err = json.getValue("err");
		if (err != null) {
			return Future.failedFuture(err instanceof JsonObject
					? ((JsonObject) err).getString("message", err.toString()) : err.toString());
		}
		final Object response = json.getValue("response");
		if (json.containsKey("response")) {
			return Future.succeededFuture(response instanceof JsonObject ? (JsonObject) response : new JsonObject());
		}
		return Future.succeededFuture(json);
	}
}
