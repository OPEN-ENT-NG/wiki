package net.atos.entng.wiki.h5p;

import fr.wseduc.mongodb.MongoDb;
import fr.wseduc.mongodb.MongoQueryBuilder;
import io.vertx.core.Handler;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.core.logging.Logger;
import io.vertx.core.logging.LoggerFactory;
import org.entcore.common.user.ExportResourceResult;
import org.entcore.common.user.RepositoryEvents;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import static com.mongodb.client.model.Filters.in;

/**
 * Keeps the H5P references in line with the wikis imported from an archive or deleted with
 * their last manager (user or group deletion), like {@code ResourceBrokerRepositoryEvents}
 * does for the resource deletion notifications.
 */
public class H5PReferencesRepositoryEvents implements RepositoryEvents {
	private static final Logger log = LoggerFactory.getLogger(H5PReferencesRepositoryEvents.class);
	private static final JsonObject PAGES_PROJECTION = new JsonObject()
			.put("pages._id", 1)
			.put("pages.content", 1)
			.put("pages.jsonContent", 1);

	private final RepositoryEvents delegate;
	private final H5PReferences references;
	private final String collection;
	private final MongoDb mongo;

	public H5PReferencesRepositoryEvents(final RepositoryEvents delegate, final H5PReferences references,
										 final String collection) {
		this(delegate, references, collection, MongoDb.getInstance());
	}

	H5PReferencesRepositoryEvents(final RepositoryEvents delegate, final H5PReferences references,
								  final String collection, final MongoDb mongo) {
		this.delegate = delegate;
		this.references = references;
		this.collection = collection;
		this.mongo = mongo;
	}

	@Override
	public void importResources(final String importId, final String userId, final String userLogin, final String userName,
								final String importPath, final String locale, final String host,
								final boolean forceImportAsDuplication, final Handler<JsonObject> handler) {
		delegate.importResources(importId, userId, userLogin, userName, importPath, locale, host, forceImportAsDuplication,
				report -> {
					handler.handle(report);
					syncImportedWikis(report);
				});
	}

	@Override
	public void deleteGroups(final JsonArray groups) {
		this.deleteGroups(groups, e -> {});
	}

	@Override
	public void deleteGroups(final JsonArray groups, final Handler<List<ResourceChanges>> handler) {
		delegate.deleteGroups(groups, changes -> {
			handler.handle(changes);
			H5PPageReferences.wikisDeleted(references, deletedIds(changes));
		});
	}

	@Override
	public void deleteUsers(final JsonArray users) {
		this.deleteUsers(users, e -> {});
	}

	@Override
	public void deleteUsers(final JsonArray users, final Handler<List<ResourceChanges>> handler) {
		delegate.deleteUsers(users, changes -> {
			handler.handle(changes);
			H5PPageReferences.wikisDeleted(references, deletedIds(changes));
		});
	}

	/** The wikis imported (new ids when duplicated): sends the activities of their pages. */
	private void syncImportedWikis(final JsonObject report) {
		final List<String> wikiIds = importedIds(report, collection);
		if (wikiIds.isEmpty()) {
			return;
		}
		mongo.find(collection, MongoQueryBuilder.build(in("_id", wikiIds)), null, PAGES_PROJECTION, message -> {
			final JsonObject body = message.body();
			if (!"ok".equals(body.getString("status"))) {
				log.warn("Could not read the imported wikis to synchronize their H5P references: " + body.getString("message"));
				return;
			}
			for (final Object wiki : body.getJsonArray("results", new JsonArray())) {
				if (wiki instanceof JsonObject) {
					final JsonObject json = (JsonObject) wiki;
					H5PPageReferences.pagesCreated(references, json.getString("_id"), json.getJsonArray("pages"));
				}
			}
		});
	}

	/** Ids of the imported documents of a collection, from the import report. */
	static List<String> importedIds(final JsonObject report, final String collection) {
		final List<String> ids = new ArrayList<>();
		if (report == null) {
			return ids;
		}
		final JsonObject idsMap = Optional.ofNullable(report.getJsonObject("resourcesIdsMap"))
				.map(map -> map.getJsonObject(collection))
				.orElse(null);
		if (idsMap != null) {
			for (final String oldId : idsMap.fieldNames()) {
				final Object newId = idsMap.getValue(oldId);
				if (newId instanceof String) {
					ids.add((String) newId);
				}
			}
		}
		return ids;
	}

	private static List<String> deletedIds(final List<ResourceChanges> changes) {
		return changes == null ? new ArrayList<>() : changes.stream()
				.filter(change -> change.deleted)
				.map(change -> change.id)
				.collect(Collectors.toList());
	}

	// Delegate all other methods to the original implementation

	@Override
	public void exportResources(final boolean exportDocuments, final boolean exportSharedResources, final String exportId,
								final String userId, final JsonArray groups, final String exportPath, final String locale,
								final String host, final Handler<ExportResourceResult> handler) {
		delegate.exportResources(exportDocuments, exportSharedResources, exportId, userId, groups, exportPath, locale, host, handler);
	}

	@Override
	public void exportResources(final JsonArray resourcesIds, final boolean exportDocuments, final boolean exportSharedResources,
								final String exportId, final String userId, final JsonArray groups, final String exportPath,
								final String locale, final String host, final Handler<ExportResourceResult> handler) {
		delegate.exportResources(resourcesIds, exportDocuments, exportSharedResources, exportId, userId, groups, exportPath,
				locale, host, handler);
	}

	@Override
	public void usersClassesUpdated(final JsonArray updates) {
		delegate.usersClassesUpdated(updates);
	}

	@Override
	public void transition(final JsonObject structure) {
		delegate.transition(structure);
	}

	@Override
	public void mergeUsers(final String keepedUserId, final String deletedUserId) {
		delegate.mergeUsers(keepedUserId, deletedUserId);
	}

	@Override
	public void removeShareGroups(final JsonArray oldGroups) {
		delegate.removeShareGroups(oldGroups);
	}

	@Override
	public void tenantsStructuresUpdated(final JsonArray addedTenantsStructures, final JsonArray deletedTenantsStructures) {
		delegate.tenantsStructuresUpdated(addedTenantsStructures, deletedTenantsStructures);
	}

	@Override
	public void timetableImported(final String uai) {
		delegate.timetableImported(uai);
	}

	@Override
	public Optional<String> getMainRepositoryName() {
		return delegate.getMainRepositoryName();
	}
}
