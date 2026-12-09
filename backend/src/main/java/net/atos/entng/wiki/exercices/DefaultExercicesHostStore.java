package net.atos.entng.wiki.exercices;

import fr.wseduc.mongodb.MongoDb;
import fr.wseduc.mongodb.MongoQueryBuilder;
import fr.wseduc.webutils.security.SecuredAction;
import io.vertx.core.Future;
import io.vertx.core.Promise;
import io.vertx.core.json.JsonObject;
import org.entcore.common.share.ShareNormalizer;

import java.util.Map;
import java.util.Optional;

import static com.mongodb.client.model.Filters.eq;

/** Wikis from MongoDB, shares normalized as for the explorer. */
public class DefaultExercicesHostStore implements ExercicesHostStore {
	/** Owner, title and shares only: pages are never loaded. */
	private static final JsonObject WIKI_PROJECTION = new JsonObject()
			.put("owner", 1)
			.put("title", 1)
			.put("shared", 1);

	private final String collection;
	private final ShareNormalizer shareNormalizer;
	private final MongoDb mongo;

	public DefaultExercicesHostStore(final String collection, final Map<String, SecuredAction> securedActions) {
		this(collection, new ShareNormalizer(securedActions), MongoDb.getInstance());
	}

	DefaultExercicesHostStore(final String collection, final ShareNormalizer shareNormalizer, final MongoDb mongo) {
		this.collection = collection;
		this.shareNormalizer = shareNormalizer;
		this.mongo = mongo;
	}

	@Override
	public Future<Optional<JsonObject>> findWiki(final String wikiId) {
		final Promise<Optional<JsonObject>> promise = Promise.promise();
		mongo.findOne(collection, MongoQueryBuilder.build(eq("_id", wikiId)), WIKI_PROJECTION, message -> {
			final JsonObject body = message.body();
			if (!"ok".equals(body.getString("status"))) {
				promise.fail(body.getString("message", "wiki.exercices.wiki.read.failed"));
				return;
			}
			final JsonObject wiki = body.getJsonObject("result");
			if (wiki == null) {
				promise.complete(Optional.empty());
				return;
			}
			shareNormalizer.addNormalizedRights(wiki, DefaultExercicesHostStore::ownerId);
			promise.complete(Optional.of(wiki));
		});
		return promise.future();
	}

	/** Owner of a wiki document, as in {@code WikiExplorerPlugin#getCreatorForModel}. */
	private static Optional<String> ownerId(final JsonObject wiki) {
		final JsonObject owner = wiki.getJsonObject("owner");
		return owner == null ? Optional.empty() : Optional.ofNullable(owner.getString("userId"));
	}
}
