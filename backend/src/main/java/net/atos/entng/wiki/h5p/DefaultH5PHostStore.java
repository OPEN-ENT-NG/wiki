package net.atos.entng.wiki.h5p;

import fr.wseduc.mongodb.MongoDb;
import fr.wseduc.mongodb.MongoQueryBuilder;
import fr.wseduc.webutils.security.SecuredAction;
import io.vertx.core.Future;
import io.vertx.core.Promise;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.entcore.common.neo4j.Neo4j;
import org.entcore.common.neo4j.Neo4jResult;
import org.entcore.common.share.ShareNormalizer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.mongodb.client.model.Filters.eq;

/** Wikis from MongoDB, user groups from Neo4j (same groups as in the user session). */
public class DefaultH5PHostStore implements H5PHostStore {
	/** Shares and page visibility only: page contents are never loaded. */
	private static final JsonObject WIKI_PROJECTION = new JsonObject()
			.put("owner", 1)
			.put("shared", 1)
			.put("pages._id", 1)
			.put("pages.isVisible", 1)
			.put("pages.author", 1);

	private static final String GROUPS_QUERY =
			"MATCH (u:User)-[:IN]->(g:Group) WHERE u.id IN {userIds} " +
			"RETURN u.id AS userId, COLLECT(DISTINCT g.id) AS groupIds";

	private final String collection;
	private final ShareNormalizer shareNormalizer;
	private final MongoDb mongo;
	private final Neo4j neo4j;

	public DefaultH5PHostStore(final String collection, final Map<String, SecuredAction> securedActions) {
		this(collection, new ShareNormalizer(securedActions), MongoDb.getInstance(), Neo4j.getInstance());
	}

	DefaultH5PHostStore(final String collection, final ShareNormalizer shareNormalizer,
						final MongoDb mongo, final Neo4j neo4j) {
		this.collection = collection;
		this.shareNormalizer = shareNormalizer;
		this.mongo = mongo;
		this.neo4j = neo4j;
	}

	@Override
	public Future<Optional<JsonObject>> findWiki(final String wikiId) {
		final Promise<Optional<JsonObject>> promise = Promise.promise();
		mongo.findOne(collection, MongoQueryBuilder.build(eq("_id", wikiId)), WIKI_PROJECTION, message -> {
			final JsonObject body = message.body();
			if (!"ok".equals(body.getString("status"))) {
				promise.fail(body.getString("message", "wiki.h5p.wiki.read.failed"));
				return;
			}
			final JsonObject wiki = body.getJsonObject("result");
			if (wiki == null) {
				promise.complete(Optional.empty());
				return;
			}
			shareNormalizer.addNormalizedRights(wiki, DefaultH5PHostStore::ownerId);
			promise.complete(Optional.of(wiki));
		});
		return promise.future();
	}

	@Override
	public Future<Map<String, List<String>>> findGroupIds(final Collection<String> userIds) {
		if (userIds == null || userIds.isEmpty()) {
			return Future.succeededFuture(new HashMap<>());
		}
		final Promise<Map<String, List<String>>> promise = Promise.promise();
		final JsonObject params = new JsonObject().put("userIds", new JsonArray(new ArrayList<>(new LinkedHashSet<>(userIds))));
		neo4j.execute(GROUPS_QUERY, params, Neo4jResult.validResultHandler(result -> {
			if (result.isLeft()) {
				promise.fail(result.left().getValue());
				return;
			}
			final Map<String, List<String>> groupIdsByUser = new HashMap<>();
			for (final Object row : result.right().getValue()) {
				if (row instanceof JsonObject) {
					final JsonObject json = (JsonObject) row;
					final List<String> groupIds = new ArrayList<>();
					for (final Object groupId : json.getJsonArray("groupIds", new JsonArray())) {
						if (groupId instanceof String) {
							groupIds.add((String) groupId);
						}
					}
					groupIdsByUser.put(json.getString("userId"), groupIds);
				}
			}
			promise.complete(groupIdsByUser);
		}));
		return promise.future();
	}

	/** Owner of a wiki document, as in {@code WikiExplorerPlugin#getCreatorForModel}. */
	private static Optional<String> ownerId(final JsonObject wiki) {
		final JsonObject owner = wiki.getJsonObject("owner");
		return owner == null ? Optional.empty() : Optional.ofNullable(owner.getString("userId"));
	}
}
