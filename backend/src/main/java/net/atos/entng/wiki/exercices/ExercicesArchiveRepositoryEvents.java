package net.atos.entng.wiki.exercices;

import fr.wseduc.mongodb.MongoDb;
import fr.wseduc.mongodb.MongoQueryBuilder;
import io.vertx.core.Future;
import io.vertx.core.Handler;
import io.vertx.core.Promise;
import io.vertx.core.Vertx;
import io.vertx.core.file.FileSystem;
import io.vertx.core.json.DecodeException;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.core.logging.Logger;
import io.vertx.core.logging.LoggerFactory;
import org.entcore.common.explorer.IExplorerPluginClient;
import org.entcore.common.explorer.to.ExplorerReindexResourcesRequest;
import org.entcore.common.user.ExportResourceResult;
import org.entcore.common.user.RepositoryEvents;
import org.entcore.common.user.UserInfos;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.LongSupplier;

import static com.mongodb.client.model.Filters.eq;

/**
 * Exercises travel with the wikis in archives, like their images: the {@code .h5p} package of
 * each exercise goes in the archive, and the import (or the duplication, which is an export
 * then an import) recreates it as a new exercise hosted by the new wiki.
 * <ul>
 *   <li>Export: once the wikis are written, the exercises found in their pages are fetched
 *   from the Exercices service and written next to them ({@link ExercicesArchiveFiles}). The
 *   service only gives the exercises hosted by the exported wiki. A package holds the answers
 *   of its exercises: the exercises of a wiki are exported only for a user who contributes to
 *   it (or manages or owns it), or who reads it with a teacher or staff profile (rule 7 of the
 *   Exercices service, 11/12/2026). Otherwise, unknown profile or rights not read included,
 *   the wiki is exported without them: once imported (or duplicated), its exercise blocks keep
 *   their old ids and play the original exercises, for whoever can read the former wiki,
 *   without their answers.</li>
 *   <li>Import: once the wikis are imported, each package is sent to the Exercices service
 *   for the new wiki and the importer, then the old ids are replaced by the new ones in the
 *   pages of the new wiki.</li>
 * </ul>
 * An exercise that fails keeps its old id: its block shows as unavailable to whoever has no
 * right on the former wiki. Failures are logged, without user id. The handler always gets the
 * result of the wiki export or import, once every exercise is written, imported or given up.
 * When the Exercices service does not answer, the remaining exercises are given up at once
 * rather than waiting for each of them.
 */
public class ExercicesArchiveRepositoryEvents implements RepositoryEvents {
	private static final Logger log = LoggerFactory.getLogger(ExercicesArchiveRepositoryEvents.class);
	/** As ExplorerRepositoryEvents after an import. */
	private static final int REINDEX_TIMES = 5;
	private static final int REINDEX_DELAY = 1000;
	private static final JsonObject PAGES_PROJECTION = new JsonObject()
			.put("pages._id", 1)
			.put("pages.content", 1)
			.put("pages.jsonContent", 1)
			.put("pages.modified", 1);

	private final RepositoryEvents delegate;
	private final ExercicesArchiveClient client;
	private final String collection;
	private final FileSystem fs;
	private final MongoDb mongo;
	private final int maxPerWiki;
	private final long timeLimit;
	private final LongSupplier clock;
	private final IExplorerPluginClient explorer;
	/** Rights of a user on a wiki, as given to the Exercices service ({@code wiki.exercices.rights}). */
	private final Function<ExercicesRightsRequest, Future<ExercicesRightsResponse>> wikiRights;
	private final ExercicesUserProfiles profiles;

	/** Profiles that export the exercises of a wiki they only read (rule 7, 11/12/2026). */
	static final Set<String> READ_EXPORT_PROFILES = Collections.unmodifiableSet(
			new HashSet<>(Arrays.asList("Teacher", "Personnel")));

	/**
	 * @param maxPerWiki most exercises exported or imported for one wiki; the next ones are
	 *                   given up
	 * @param timeLimit  milliseconds for all the exercises of one export or import; the
	 *                   exercises not started by then are given up
	 * @param explorer   explorer of the wikis, told when the pages of an imported wiki change
	 * @param hosts      rights of a user on a wiki, which decide, with their profile, whether the
	 *                   exercises of an exported wiki go in the archive
	 */
	public ExercicesArchiveRepositoryEvents(final RepositoryEvents delegate, final ExercicesArchiveClient client,
											final String collection, final Vertx vertx, final int maxPerWiki,
											final long timeLimit, final IExplorerPluginClient explorer,
											final ExercicesHostService hosts) {
		this(delegate, client, collection, vertx.fileSystem(), MongoDb.getInstance(), maxPerWiki, timeLimit,
				System::currentTimeMillis, explorer, hosts::rights, ExercicesUserProfiles.fromSessions(vertx.eventBus()));
	}

	ExercicesArchiveRepositoryEvents(final RepositoryEvents delegate, final ExercicesArchiveClient client,
									 final String collection, final FileSystem fs, final MongoDb mongo,
									 final int maxPerWiki, final long timeLimit, final LongSupplier clock,
									 final IExplorerPluginClient explorer,
									 final Function<ExercicesRightsRequest, Future<ExercicesRightsResponse>> wikiRights,
									 final ExercicesUserProfiles profiles) {
		this.delegate = delegate;
		this.client = client;
		this.collection = collection;
		this.fs = fs;
		this.mongo = mongo;
		this.maxPerWiki = maxPerWiki;
		this.timeLimit = timeLimit;
		this.clock = clock;
		this.explorer = explorer;
		this.wikiRights = wikiRights;
		this.profiles = profiles;
	}

	// ------------------------------------------------------------------------------------------
	// Export
	// ------------------------------------------------------------------------------------------

	@Override
	public void exportResources(final boolean exportDocuments, final boolean exportSharedResources, final String exportId,
								final String userId, final JsonArray groups, final String exportPath, final String locale,
								final String host, final Handler<ExportResourceResult> handler) {
		delegate.exportResources(exportDocuments, exportSharedResources, exportId, userId, groups, exportPath, locale, host,
				result -> afterExport(result, userId, groups, handler));
	}

	@Override
	public void exportResources(final JsonArray resourcesIds, final boolean exportDocuments, final boolean exportSharedResources,
								final String exportId, final String userId, final JsonArray groups, final String exportPath,
								final String locale, final String host, final Handler<ExportResourceResult> handler) {
		delegate.exportResources(resourcesIds, exportDocuments, exportSharedResources, exportId, userId, groups, exportPath,
				locale, host, result -> afterExport(result, userId, groups, handler));
	}

	private void afterExport(final ExportResourceResult result, final String userId, final JsonArray groups,
							 final Handler<ExportResourceResult> handler) {
		if (result == null || !result.isOk() || result.getExportPath() == null) {
			handler.handle(result);
			return;
		}
		Future<Void> exported;
		try {
			exported = exportPackages(result.getExportPath(), userId, groupIds(groups));
		} catch (RuntimeException e) {
			exported = Future.failedFuture(e);
		}
		exported.onComplete(ar -> {
			if (ar.failed()) {
				log.error("Exercises of the exported wikis not written", ar.cause());
			}
			handler.handle(result);
		});
	}

	/**
	 * Writes the package of each exercise of the wikis written in {@code dir} whose exercises
	 * the user may export ({@link #exportable}).
	 */
	Future<Void> exportPackages(final String dir, final String userId, final List<String> groupIds) {
		return exportedWikis(dir).compose(wikis -> exportable(wikis, userId, groupIds)).compose(wikis -> {
			final Tally tally = new Tally(clock, clock.getAsLong() + timeLimit, "exported");
			Future<Void> chain = Future.succeededFuture();
			for (final Map.Entry<String, List<String>> wiki : wikis.entrySet()) {
				final List<String> activityIds = limited(wiki.getKey(), wiki.getValue(), tally);
				for (final String activityId : activityIds) {
					chain = chain.compose(v -> exportPackage(dir, wiki.getKey(), activityId, tally));
				}
			}
			return chain.onSuccess(v -> {
				if (tally.total() > 0) {
					log.info("Exercises of the exported wikis: " + tally);
				}
			});
		});
	}

	private Future<Void> exportPackage(final String dir, final String wikiId, final String activityId, final Tally tally) {
		if (tally.givenUp()) {
			tally.failed++;
			return Future.succeededFuture();
		}
		final Optional<String> fileName = ExercicesArchiveFiles.fileName(wikiId, activityId);
		if (!fileName.isPresent()) {
			log.warn("Exercise " + activityId + " of wiki " + wikiId + " not exported: unexpected id");
			tally.failed++;
			return Future.succeededFuture();
		}
		final String path = dir + File.separator + fileName.get();
		return client.exportPackage(activityId, wikiId, path).<Void>map(written -> {
			if (written) {
				tally.done++;
			} else {
				// unknown, deleted, or hosted by another wiki (block copied by hand)
				log.info("Exercise " + activityId + " of wiki " + wikiId + " not exported: not hosted by this wiki");
				tally.skipped++;
			}
			return null;
		}).recover(e -> {
			tally.failed++;
			if (e instanceof ExercicesUnavailableException) {
				tally.unavailable = true;
				log.error("Exercices service unavailable, exercises of the exported wikis given up: " + e.getMessage());
			} else {
				log.warn("Exercise " + activityId + " of wiki " + wikiId + " not exported: " + e.getMessage());
			}
			return Future.succeededFuture();
		});
	}

	/** Group ids of the export request, without anything else. */
	private static List<String> groupIds(final JsonArray groups) {
		final List<String> ids = new ArrayList<>();
		if (groups != null) {
			for (final Object group : groups) {
				if (group instanceof String) {
					ids.add((String) group);
				}
			}
		}
		return ids;
	}

	/**
	 * The wikis among {@code wikis} whose exercises the user may export: those they contribute
	 * to (or manage or own), and, with a teacher or staff profile, those they read. A package
	 * holds the answers of its exercises: a student or a parent who only reads a wiki does not
	 * get them through an archive, as they would not through a copy. Rights not read (database
	 * error) count as none, and an unknown profile as the most restricted one.
	 */
	private Future<Map<String, List<String>>> exportable(final Map<String, List<String>> wikis, final String userId,
														  final List<String> groupIds) {
		if (wikis.isEmpty()) {
			return Future.succeededFuture(wikis);
		}
		return profiles.profileOf(userId).recover(e -> Future.succeededFuture(Optional.empty())).compose(profile -> {
			final boolean readExports = profile.map(READ_EXPORT_PROFILES::contains).orElse(false);
			final Map<String, List<String>> allowed = new LinkedHashMap<>();
			Future<Void> chain = Future.succeededFuture();
			for (final Map.Entry<String, List<String>> wiki : wikis.entrySet()) {
				chain = chain.compose(v -> rightsOn(wiki.getKey(), userId, groupIds).map(rights -> {
					if (rights.isContrib() || (readExports && rights.isRead())) {
						allowed.put(wiki.getKey(), wiki.getValue());
					} else {
						log.info("Exercises of wiki " + wiki.getKey() + " left out of the export: the exporting user "
								+ "does not contribute to it (" + wiki.getValue().size() + " exercises)");
					}
					return (Void) null;
				}));
			}
			return chain.map(v -> allowed);
		});
	}

	private Future<ExercicesRightsResponse> rightsOn(final String wikiId, final String userId,
													 final List<String> groupIds) {
		Future<ExercicesRightsResponse> rights;
		try {
			rights = wikiRights.apply(new ExercicesRightsRequest(userId, groupIds, wikiId));
		} catch (RuntimeException e) {
			rights = Future.failedFuture(e);
		}
		return rights.recover(e -> {
			log.warn("Rights on wiki " + wikiId + " not read, its exercises left out of the export: " + e.getMessage());
			return Future.succeededFuture(ExercicesRightsResponse.NONE);
		});
	}

	/**
	 * The wikis written by the export in {@code dir}: their id and the exercises of their
	 * exported pages (hidden pages may have been left out for the exporting user).
	 */
	private Future<Map<String, List<String>>> exportedWikis(final String dir) {
		final Map<String, List<String>> wikis = new LinkedHashMap<>();
		return fs.readDir(dir).compose(paths -> {
			Future<Void> chain = Future.succeededFuture();
			for (final String path : paths) {
				chain = chain.compose(v -> readWiki(path).map(wiki -> {
					wiki.ifPresent(w -> {
						final List<String> activityIds = ExercicesActivityIds.fromPages(w.getJsonArray("pages"));
						if (!activityIds.isEmpty()) {
							wikis.put(w.getString("_id"), activityIds);
						}
					});
					return (Void) null;
				}));
			}
			return chain.map(v -> wikis);
		});
	}

	/** A wiki document of the export folder, empty for any other file. */
	private Future<Optional<JsonObject>> readWiki(final String path) {
		return fs.props(path).<Optional<JsonObject>>compose(props -> {
			if (!props.isRegularFile()) {
				return Future.succeededFuture(Optional.<JsonObject>empty());
			}
			return fs.readFile(path).map(content -> {
				if (ExercicesArchiveFiles.isZip(content)) {
					return Optional.<JsonObject>empty();
				}
				try {
					final JsonObject json = content.toJsonObject();
					return json.getValue("_id") instanceof String && json.getValue("pages") instanceof JsonArray
							? Optional.of(json)
							: Optional.<JsonObject>empty();
				} catch (DecodeException | ClassCastException e) {
					return Optional.<JsonObject>empty();
				}
			});
		}).recover(e -> {
			log.warn("File of the wiki export not read: " + e.getMessage());
			return Future.succeededFuture(Optional.empty());
		});
	}

	// ------------------------------------------------------------------------------------------
	// Import and duplication
	// ------------------------------------------------------------------------------------------

	@Override
	public void importResources(final String importId, final String userId, final String userLogin, final String userName,
								final String importPath, final String locale, final String host,
								final boolean forceImportAsDuplication, final Handler<JsonObject> handler) {
		delegate.importResources(importId, userId, userLogin, userName, importPath, locale, host, forceImportAsDuplication,
				report -> {
					Future<Void> imported;
					try {
						final UserInfos importer = new UserInfos();
						importer.setUserId(userId);
						importer.setLogin(userLogin);
						importer.setFirstName(userName);
						imported = importPackages(importPath, importer, report);
					} catch (RuntimeException e) {
						imported = Future.failedFuture(e);
					}
					imported.onComplete(ar -> {
						if (ar.failed()) {
							log.error("Exercises of the imported wikis not imported", ar.cause());
						}
						handler.handle(report);
					});
				});
	}

	/**
	 * Imports the packages of the archive for the wikis imported, then replaces the old ids
	 * of the imported exercises in the pages of each new wiki.
	 */
	Future<Void> importPackages(final String importPath, final UserInfos importer, final JsonObject report) {
		final Map<String, String> wikiIds = importedWikiIds(report, collection);
		if (wikiIds.isEmpty() || importPath == null) {
			return Future.succeededFuture();
		}
		return fs.readDir(importPath).compose(paths -> {
			// packages by former wiki, for the wikis imported only
			final Map<String, Map<String, String>> packagesByWiki = new LinkedHashMap<>();
			for (final String path : paths) {
				ExercicesArchiveFiles.parse(new File(path).getName())
						.filter(file -> wikiIds.containsKey(file.getWikiId()))
						.ifPresent(file -> packagesByWiki.computeIfAbsent(file.getWikiId(), k -> new LinkedHashMap<>())
								.put(file.getActivityId(), path));
			}
			final Tally tally = new Tally(clock, clock.getAsLong() + timeLimit, "imported");
			Future<Void> chain = Future.succeededFuture();
			for (final Map.Entry<String, Map<String, String>> wiki : packagesByWiki.entrySet()) {
				final String newWikiId = wikiIds.get(wiki.getKey());
				chain = chain
						.compose(v -> importWiki(newWikiId, wiki.getValue(), importer, tally))
						// already logged: the next wikis go on
						.recover(e -> Future.succeededFuture());
			}
			return chain.onSuccess(v -> {
				if (tally.total() > 0) {
					log.info("Exercises of the imported wikis: " + tally);
				}
			});
		});
	}

	/**
	 * Imports the packages of one wiki, once read from the database: nothing when it is not
	 * there (its insertion failed), and only the exercises its pages hold (an archive may carry
	 * other packages), up to the limit per wiki.
	 *
	 * @param packages package file by former exercise id
	 */
	private Future<Void> importWiki(final String wikiId, final Map<String, String> packages, final UserInfos importer,
									final Tally tally) {
		return readPages(wikiId).compose(pages -> {
			if (pages == null) {
				log.warn("Wiki " + wikiId + " not found after its import: its " + packages.size()
						+ " exercises are not imported");
				tally.failed += packages.size();
				return Future.succeededFuture();
			}
			final List<String> referenced = new ArrayList<>();
			for (final String activityId : ExercicesActivityIds.fromPages(pages)) {
				if (packages.containsKey(activityId)) {
					referenced.add(activityId);
				}
			}
			if (referenced.size() < packages.size()) {
				log.info((packages.size() - referenced.size()) + " exercises of the archive of wiki " + wikiId
						+ " not imported: none of its pages holds them");
				tally.skipped += packages.size() - referenced.size();
			}
			final Map<String, String> selected = new LinkedHashMap<>();
			for (final String activityId : limited(wikiId, referenced, tally)) {
				selected.put(activityId, packages.get(activityId));
			}
			return importWikiPackages(wikiId, selected, importer.getUserId(), tally)
					.compose(newIds -> replaceInWiki(wikiId, pages, newIds, importer));
		});
	}

	/** The first exercises of a wiki, up to the limit; the next ones are given up. */
	private List<String> limited(final String wikiId, final List<String> activityIds, final Tally tally) {
		if (activityIds.size() <= maxPerWiki) {
			return activityIds;
		}
		log.warn("Wiki " + wikiId + " holds " + activityIds.size() + " exercises: only the first " + maxPerWiki
				+ " go with it");
		tally.failed += activityIds.size() - maxPerWiki;
		return activityIds.subList(0, maxPerWiki);
	}

	/** @return the pages of a wiki ({@code _id}, {@code content}, {@code jsonContent}), null when absent */
	private Future<JsonArray> readPages(final String wikiId) {
		final Promise<JsonArray> found = Promise.promise();
		mongo.findOne(collection, MongoQueryBuilder.build(eq("_id", wikiId)), PAGES_PROJECTION, message -> {
			final JsonObject body = message.body();
			if ("ok".equals(body.getString("status"))) {
				final JsonObject wiki = body.getJsonObject("result");
				found.complete(wiki == null ? null : wiki.getJsonArray("pages", new JsonArray()));
			} else {
				found.fail(body.getString("message", "wiki not read"));
			}
		});
		return found.future().onFailure(e -> log.error("Wiki " + wikiId + " not read after its import: " + e.getMessage()));
	}

	/** @return new id by old id, for the exercises imported */
	private Future<Map<String, String>> importWikiPackages(final String wikiId, final Map<String, String> packages,
														   final String userId, final Tally tally) {
		final Map<String, String> newIds = new HashMap<>();
		Future<Void> chain = Future.succeededFuture();
		for (final Map.Entry<String, String> pkg : packages.entrySet()) {
			final String activityId = pkg.getKey();
			chain = chain.compose(v -> {
				if (tally.givenUp()) {
					tally.failed++;
					return Future.succeededFuture();
				}
				return client.importPackageFile(pkg.getValue(), wikiId, userId, tally.deadline)
						.map(newId -> {
							newIds.put(activityId, newId);
							tally.done++;
							return (Void) null;
						})
						.recover(e -> {
							tally.failed++;
							if (e instanceof ExercicesUnavailableException) {
								tally.unavailable = true;
								log.error("Exercices service unavailable, exercises of the imported wikis given up: "
										+ e.getMessage());
							} else {
								log.warn("Exercise " + activityId + " not imported in wiki " + wikiId
										+ ", the page keeps its former id: " + e.getMessage());
							}
							return Future.succeededFuture();
						});
			});
		}
		return chain.map(v -> newIds);
	}

	/**
	 * Replaces the old ids by the new ones in the pages of a wiki, page by page, then tells the
	 * explorer, as a page update of the wiki does.
	 */
	private Future<Void> replaceInWiki(final String wikiId, final JsonArray pages, final Map<String, String> newIds,
									   final UserInfos importer) {
		if (newIds.isEmpty()) {
			return Future.succeededFuture();
		}
		final List<Boolean> updated = new ArrayList<>();
		Future<Void> chain = Future.succeededFuture();
		for (final Object page : pages) {
			if (page instanceof JsonObject && ((JsonObject) page).getValue("_id") instanceof String) {
				chain = chain.compose(v -> replaceInPage(wikiId, (JsonObject) page, newIds, true).map(done -> {
					updated.add(done);
					return (Void) null;
				}));
			}
		}
		return chain.onSuccess(v -> {
			if (updated.contains(true)) {
				reindex(wikiId, importer);
			}
		});
	}

	/**
	 * Replaces the ids in one page, only if it has not changed since it was read
	 * ({@code content} and {@code modified}, which every write of a page content sets); when
	 * it has, reads it again and tries once more.
	 *
	 * @return whether the page was updated
	 */
	private Future<Boolean> replaceInPage(final String wikiId, final JsonObject page, final Map<String, String> newIds,
										  final boolean retry) {
		final JsonObject replaced = page.copy();
		if (!ExercicesActivityIds.replaceInPage(replaced, newIds)) {
			return Future.succeededFuture(false);
		}
		final String pageId = page.getString("_id");
		return compareAndSetPage(wikiId, page, replaced).compose(done -> {
			if (done || !retry) {
				if (!done) {
					log.error("Ids of the exercises imported in wiki " + wikiId + " not replaced in page " + pageId
							+ ": it keeps changing");
				}
				return Future.succeededFuture(done);
			}
			return readPages(wikiId).compose(pages -> {
				final JsonObject fresh = findPage(pages, pageId);
				return fresh == null ? Future.succeededFuture(false) : replaceInPage(wikiId, fresh, newIds, false);
			});
		}).recover(e -> {
			log.error("Ids of the exercises imported in wiki " + wikiId + " not replaced in page " + pageId + ": "
					+ e.getMessage());
			return Future.succeededFuture(false);
		});
	}

	/** @return whether the page, still as read, was updated */
	private Future<Boolean> compareAndSetPage(final String wikiId, final JsonObject read, final JsonObject replaced) {
		final JsonObject criteria = new JsonObject()
				.put("_id", wikiId)
				.put("pages", new JsonObject().put("$elemMatch", new JsonObject()
						.put("_id", read.getString("_id"))
						// null also matches a missing field
						.put("content", read.getValue("content"))
						.put("modified", read.getValue("modified"))));
		final JsonObject now = MongoDb.now();
		final JsonObject set = new JsonObject()
				.put("pages.$.modified", now)
				.put("modified", now);
		if (replaced.getValue("content") != null) {
			set.put("pages.$.content", replaced.getValue("content"));
		}
		if (replaced.getValue("jsonContent") != null) {
			set.put("pages.$.jsonContent", replaced.getValue("jsonContent"));
		}
		final Promise<Boolean> promise = Promise.promise();
		mongo.update(collection, criteria, new JsonObject().put("$set", set), message -> {
			final JsonObject body = message.body();
			if ("ok".equals(body.getString("status"))) {
				final Object number = body.getValue("number");
				promise.complete(number instanceof Number && ((Number) number).longValue() > 0);
			} else {
				promise.fail(body.getString("message", "page not updated"));
			}
		});
		return promise.future();
	}

	private static JsonObject findPage(final JsonArray pages, final String pageId) {
		if (pages != null) {
			for (final Object page : pages) {
				if (page instanceof JsonObject && pageId.equals(((JsonObject) page).getValue("_id"))) {
					return (JsonObject) page;
				}
			}
		}
		return null;
	}

	/** The wiki modification date changed: the explorer indexes it (never its page contents). */
	private void reindex(final String wikiId, final UserInfos importer) {
		if (explorer == null) {
			return;
		}
		try {
			final Future<?> reindexed = explorer.tryReindex(importer,
					new ExplorerReindexResourcesRequest(Collections.singleton(wikiId)), REINDEX_TIMES, REINDEX_DELAY);
			if (reindexed != null) {
				reindexed.onFailure(e -> log.warn("Wiki " + wikiId + " not reindexed after its exercises: " + e.getMessage()));
			}
		} catch (RuntimeException e) {
			log.warn("Wiki " + wikiId + " not reindexed after its exercises: " + e.getMessage());
		}
	}

	/** Former id to new id of the documents imported in a collection, from the import report. */
	static Map<String, String> importedWikiIds(final JsonObject report, final String collection) {
		final Map<String, String> ids = new LinkedHashMap<>();
		final Object resourcesIdsMap = report == null ? null : report.getValue("resourcesIdsMap");
		if (!(resourcesIdsMap instanceof JsonObject)) {
			return ids;
		}
		final Object idsMap = ((JsonObject) resourcesIdsMap).getValue(collection);
		if (idsMap instanceof JsonObject) {
			for (final String oldId : ((JsonObject) idsMap).fieldNames()) {
				final Object newId = ((JsonObject) idsMap).getValue(oldId);
				if (newId instanceof String) {
					ids.put(oldId, (String) newId);
				}
			}
		}
		return ids;
	}

	/** Exercises of one export or import, for the logs. */
	private static final class Tally {
		private final LongSupplier clock;
		/** Time (of the clock) after which no exercise starts. */
		final long deadline;
		private final String what;
		int done;
		int skipped;
		int failed;
		boolean unavailable;
		private boolean late;

		Tally(final LongSupplier clock, final long deadline, final String what) {
			this.clock = clock;
			this.deadline = deadline;
			this.what = what;
		}

		/** Whether the next exercises are given up: service unavailable, or time limit reached. */
		boolean givenUp() {
			if (!unavailable && !late && clock.getAsLong() > deadline) {
				late = true;
				log.error("Time limit reached, the remaining exercises of the " + what + " wikis are given up");
			}
			return unavailable || late;
		}

		int total() {
			return done + skipped + failed;
		}

		@Override
		public String toString() {
			return done + " done, " + skipped + " left out (not hosted by their wiki, or in no page), "
					+ failed + " failed or given up";
		}
	}

	// ------------------------------------------------------------------------------------------
	// Everything else goes to the wiki repository events
	// ------------------------------------------------------------------------------------------

	@Override
	public void deleteGroups(final JsonArray groups) {
		delegate.deleteGroups(groups);
	}

	@Override
	public void deleteGroups(final JsonArray groups, final Handler<List<ResourceChanges>> handler) {
		delegate.deleteGroups(groups, handler);
	}

	@Override
	public void deleteUsers(final JsonArray users) {
		delegate.deleteUsers(users);
	}

	@Override
	public void deleteUsers(final JsonArray users, final Handler<List<ResourceChanges>> handler) {
		delegate.deleteUsers(users, handler);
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
