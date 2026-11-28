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

	/**
	 * The wikis imported: sends the activities of their pages. A wiki imported under a new id
	 * (duplication) cannot keep the activities of its source, which belong to the source wiki:
	 * their blocks are removed from its pages instead.
	 */
	private void syncImportedWikis(final JsonObject report) {
		final List<String> wikiIds = importedIds(report, collection);
		if (wikiIds.isEmpty()) {
			return;
		}
		final List<String> duplicatedIds = duplicatedIds(report, collection);
		mongo.find(collection, MongoQueryBuilder.build(in("_id", wikiIds)), null, PAGES_PROJECTION, message -> {
			final JsonObject body = message.body();
			if (!"ok".equals(body.getString("status"))) {
				log.warn("Could not read the imported wikis to synchronize their H5P references: " + body.getString("message"));
				return;
			}
			for (final Object wiki : body.getJsonArray("results", new JsonArray())) {
				if (wiki instanceof JsonObject) {
					final JsonObject json = (JsonObject) wiki;
					if (duplicatedIds.contains(json.getString("_id"))) {
						removeBlocksOfDuplicatedWiki(json);
					} else {
						H5PPageReferences.pagesCreated(references, json.getString("_id"), json.getJsonArray("pages"));
					}
				}
			}
		});
	}

	private void removeBlocksOfDuplicatedWiki(final JsonObject wiki) {
		final String wikiId = wiki.getString("_id");
		final JsonArray pages = wiki.getJsonArray("pages");
		if (pages == null) {
			return;
		}
		for (final Object item : pages) {
			if (!(item instanceof JsonObject)) {
				continue;
			}
			final JsonObject page = (JsonObject) item;
			final String pageId = page.getString("_id");
			if (pageId == null || H5PContentIds.fromPage(page).isEmpty()) {
				continue;
			}
			H5PBlocks.removeFromPage(page);
			final JsonObject set = new JsonObject();
			if (page.getValue("content") != null) {
				set.put("pages.$.content", page.getValue("content"));
			}
			if (page.getValue("jsonContent") != null) {
				set.put("pages.$.jsonContent", page.getValue("jsonContent"));
			}
			mongo.update(collection,
					new JsonObject().put("_id", wikiId).put("pages._id", pageId),
					new JsonObject().put("$set", set),
					message -> {
						if (!"ok".equals(message.body().getString("status"))) {
							log.warn("Could not remove the H5P blocks of page " + pageId + " of the imported wiki " + wikiId
									+ ": " + message.body().getString("message"));
						} else {
							log.warn("Page " + pageId + " of the imported wiki " + wikiId
									+ " lost its H5P activity blocks: an activity cannot be shared between wikis");
						}
					});
		}
	}

	/** Ids of the imported documents of a collection that got a new id (duplication). */
	static List<String> duplicatedIds(final JsonObject report, final String collection) {
		final List<String> ids = new ArrayList<>();
		final JsonObject idsMap = idsMap(report, collection);
		if (idsMap != null) {
			for (final String oldId : idsMap.fieldNames()) {
				final Object newId = idsMap.getValue(oldId);
				if (newId instanceof String && !newId.equals(oldId)) {
					ids.add((String) newId);
				}
			}
		}
		return ids;
	}

	private static JsonObject idsMap(final JsonObject report, final String collection) {
		return report == null ? null : Optional.ofNullable(report.getJsonObject("resourcesIdsMap"))
				.map(map -> map.getJsonObject(collection))
				.orElse(null);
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
