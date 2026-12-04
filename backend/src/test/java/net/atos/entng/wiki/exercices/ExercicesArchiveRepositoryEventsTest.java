package net.atos.entng.wiki.exercices;

import fr.wseduc.mongodb.MongoDb;
import io.vertx.core.Handler;
import io.vertx.core.Vertx;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.unit.Async;
import io.vertx.ext.unit.TestContext;
import io.vertx.ext.unit.junit.VertxUnitRunner;
import io.vertx.core.Future;
import org.entcore.common.explorer.IExplorerPluginClient;
import org.entcore.common.user.ExportResourceResult;
import org.entcore.common.user.RepositoryEvents;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@RunWith(VertxUnitRunner.class)
public class ExercicesArchiveRepositoryEventsTest {
	private static final String MONGO_ADDRESS = "test.wiki.exercices.archive.mongo";
	private static final int CHUNK = ExercicesArchiveClient.CHUNK_SIZE;

	private static final String WIKI = "3f1c7c2a-0d4e-4c3b-9a43-111111111111";
	private static final String WIKI_2 = "3f1c7c2a-0d4e-4c3b-9a43-222222222222";
	private static final String OTHER_WIKI = "3f1c7c2a-0d4e-4c3b-9a43-333333333333";
	private static final String NEW_WIKI = "3f1c7c2a-0d4e-4c3b-9a43-444444444444";
	private static final String ID_1 = "0b6f9a4e-1c1d-4d8e-9a55-3f2b8c7d6e01";
	private static final String ID_2 = "7d1e2f30-aaaa-4bbb-8ccc-0123456789ab";
	private static final String FOREIGN = "11111111-2222-4333-8444-555555555555";

	@Rule
	public final TemporaryFolder folder = new TemporaryFolder();

	private Vertx vertx;
	private RepositoryEvents delegate;
	private FakeExercicesService service;
	private ExercicesArchiveRepositoryEvents events;
	/** Wiki returned by the fake persistor. */
	private JsonObject storedWiki;
	/** Requests received by the fake persistor. */
	private final List<JsonObject> mongoRequests = new ArrayList<>();
	/** Documents modified by the next updates (1 when empty). */
	private final Deque<Integer> updated = new ArrayDeque<>();
	/** Run after each update, before its reply. */
	private Runnable afterUpdate = () -> {};
	private IExplorerPluginClient explorer;

	@Before
	public void setUp() {
		vertx = Vertx.vertx();
		vertx.eventBus().<JsonObject>consumer(MONGO_ADDRESS, message -> {
			mongoRequests.add(message.body());
			if ("findone".equals(message.body().getString("action"))) {
				message.reply(new JsonObject().put("status", "ok").put("result", storedWiki));
			} else {
				final int number = updated.isEmpty() ? 1 : updated.poll();
				afterUpdate.run();
				message.reply(new JsonObject().put("status", "ok").put("number", (long) number));
			}
		});
		MongoDb.getInstance().init(vertx.eventBus(), MONGO_ADDRESS);
		delegate = mock(RepositoryEvents.class);
		explorer = mock(IExplorerPluginClient.class);
		when(explorer.tryReindex(any(), any(), anyInt(), anyInt()))
				.thenReturn(Future.succeededFuture(new IExplorerPluginClient.IndexResponse(1, 0)));
		service = new FakeExercicesService();
		events = new ExercicesArchiveRepositoryEvents(delegate,
				new ExercicesArchiveClient(service, vertx.fileSystem(), 1000L, 5000L, 10L * CHUNK), "wiki", vertx.fileSystem(),
				MongoDb.getInstance(), 200, 60000L, System::currentTimeMillis, explorer);
	}

	@After
	public void tearDown(final TestContext context) {
		vertx.close().onComplete(context.asyncAssertSuccess());
	}

	private static String block(final String id) {
		return "<div data-type=\"h5p\" data-activity-id=\"" + id + "\"><a href=\"/exercices/embed/" + id
				+ "\">Activité interactive</a></div>";
	}

	private static JsonObject doc(final String... ids) {
		final JsonArray content = new JsonArray();
		for (final String id : ids) {
			content.add(new JsonObject().put("type", "h5p").put("attrs", new JsonObject().put("activityId", id)));
		}
		return new JsonObject().put("type", "doc").put("content", content);
	}

	private static JsonObject page(final String id, final String... activityIds) {
		final StringBuilder html = new StringBuilder("<p>page</p>");
		for (final String activityId : activityIds) {
			html.append(block(activityId));
		}
		return new JsonObject().put("_id", id).put("content", html.toString()).put("jsonContent", doc(activityIds));
	}

	private static void write(final File file, final Buffer content) throws IOException {
		Files.write(file.toPath(), content.getBytes());
	}

	private static Buffer read(final File file) throws IOException {
		return Buffer.buffer(Files.readAllBytes(file.toPath()));
	}

	/** The wiki export writes its documents in {@code dir}, then answers. */
	private void delegateExportsInto(final File dir, final boolean ok) {
		doAnswer(invocation -> {
			final Handler<ExportResourceResult> handler = invocation.getArgument(9);
			handler.handle(new ExportResourceResult(ok, dir.getAbsolutePath()));
			return null;
		}).when(delegate).exportResources(any(), anyBoolean(), anyBoolean(), anyString(), anyString(), any(), anyString(),
				anyString(), anyString(), any());
		doAnswer(invocation -> {
			final Handler<ExportResourceResult> handler = invocation.getArgument(8);
			handler.handle(new ExportResourceResult(ok, dir.getAbsolutePath()));
			return null;
		}).when(delegate).exportResources(anyBoolean(), anyBoolean(), anyString(), anyString(), any(), anyString(),
				anyString(), anyString(), any());
	}

	/** Two exported wikis, the first one with an exercise hosted by another wiki, and the documents. */
	private File exportFolder() throws IOException {
		final File dir = folder.newFolder("Wiki");
		write(new File(dir, "Mon wiki"), new JsonObject().put("_id", WIKI).put("title", "Mon wiki")
				.put("pages", new JsonArray().add(page("p1", ID_1)).add(page("p2", FOREIGN, ID_1))).toBuffer());
		write(new File(dir, "Autre wiki"), new JsonObject().put("_id", WIKI_2).put("title", "Autre wiki")
				.put("pages", new JsonArray().add(page("p3", ID_2))).toBuffer());
		final File documents = new File(dir, "Documents");
		ensure(documents.mkdir());
		write(new File(documents, "image_0b6f9a4e-1c1d-4d8e-9a55-3f2b8c7d6e77.png"), Buffer.buffer("png"));
		return dir;
	}

	private static void ensure(final boolean created) {
		if (!created) {
			throw new IllegalStateException("folder not created");
		}
	}

	@Test
	public void exportWritesThePackageOfEachExerciseNextToItsWiki(final TestContext context) throws IOException {
		final File dir = exportFolder();
		final Buffer pkg1 = FakeExercicesService.packageOf("quiz", 2 * CHUNK + 100);
		final Buffer pkg2 = FakeExercicesService.packageOf("dictation", 1000);
		service.host(ID_1, WIKI, pkg1);
		service.host(ID_2, WIKI_2, pkg2);
		service.host(FOREIGN, OTHER_WIKI, FakeExercicesService.packageOf("foreign", 100));
		delegateExportsInto(dir, true);

		final Async async = context.async();
		final AtomicInteger answers = new AtomicInteger();
		events.exportResources(new JsonArray().add(WIKI).add(WIKI_2), true, true, "export", "user", new JsonArray(),
				folder.getRoot().getAbsolutePath(), "fr", "host", result -> {
					context.assertEquals(1, answers.incrementAndGet());
					context.assertTrue(result.isOk());
					context.assertEquals(dir.getAbsolutePath(), result.getExportPath());
					try {
						context.assertEquals(pkg1, read(new File(dir, "exercice_" + WIKI + "_" + ID_1 + ".h5p")));
						context.assertEquals(pkg2, read(new File(dir, "exercice_" + WIKI_2 + "_" + ID_2 + ".h5p")));
					} catch (IOException e) {
						context.fail(e);
					}
					// the foreign exercise is asked for, then left out
					context.assertFalse(new File(dir, "exercice_" + WIKI + "_" + FOREIGN + ".h5p").exists());
					context.assertEquals(Arrays.asList("Autre wiki", "Documents", "Mon wiki",
							"exercice_" + WIKI + "_" + ID_1 + ".h5p", "exercice_" + WIKI_2 + "_" + ID_2 + ".h5p"),
							sortedNames(dir));
					async.complete();
				});
	}

	@Test
	public void exportStopsAtTheLimitPerWiki(final TestContext context) throws IOException {
		final File dir = exportFolder();
		service.host(ID_1, WIKI, FakeExercicesService.packageOf("quiz", 100));
		service.host(FOREIGN, WIKI, FakeExercicesService.packageOf("second", 100));
		service.host(ID_2, WIKI_2, FakeExercicesService.packageOf("dictation", 100));
		delegateExportsInto(dir, true);
		events = new ExercicesArchiveRepositoryEvents(delegate,
				new ExercicesArchiveClient(service, vertx.fileSystem(), 1000L, 5000L, 10L * CHUNK), "wiki", vertx.fileSystem(),
				MongoDb.getInstance(), 1, 60000L, System::currentTimeMillis, explorer);

		final Async async = context.async();
		events.exportResources(new JsonArray().add(WIKI).add(WIKI_2), true, true, "export", "user", new JsonArray(),
				folder.getRoot().getAbsolutePath(), "fr", "host", result -> {
					// the first exercise of each wiki
					context.assertEquals(Arrays.asList("Autre wiki", "Documents", "Mon wiki",
							"exercice_" + WIKI + "_" + ID_1 + ".h5p", "exercice_" + WIKI_2 + "_" + ID_2 + ".h5p"),
							sortedNames(dir));
					async.complete();
				});
	}

	@Test
	public void exportInErrorForOneExerciseGoesOnWithTheNext(final TestContext context) throws IOException {
		final File dir = exportFolder();
		service.host(ID_1, WIKI, FakeExercicesService.packageOf("quiz", 100));
		service.host(ID_2, WIKI_2, FakeExercicesService.packageOf("dictation", 100));
		delegateExportsInto(dir, true);
		// the service fails on ID_1 (database or S3)
		final ExercicesNats failingOnId1 = (subject, message, timeout) -> ID_1.equals(message.getString("activityId"))
				? Future.succeededFuture(new JsonObject().put("status", "error"))
				: service.request(subject, message, timeout);
		events = new ExercicesArchiveRepositoryEvents(delegate,
				new ExercicesArchiveClient(failingOnId1, vertx.fileSystem(), 1000L, 5000L, 10L * CHUNK), "wiki",
				vertx.fileSystem(), MongoDb.getInstance(), 200, 60000L, System::currentTimeMillis, explorer);

		final Async async = context.async();
		events.exportResources(new JsonArray().add(WIKI).add(WIKI_2), true, true, "export", "user", new JsonArray(),
				folder.getRoot().getAbsolutePath(), "fr", "host", result -> {
					context.assertEquals(Arrays.asList("Autre wiki", "Documents", "Mon wiki",
							"exercice_" + WIKI_2 + "_" + ID_2 + ".h5p"), sortedNames(dir));
					async.complete();
				});
	}

	@Test
	public void exportWithoutTheServiceAnswersAfterOneRequest(final TestContext context) throws IOException {
		final File dir = exportFolder();
		service.unavailable = true;
		delegateExportsInto(dir, true);

		final Async async = context.async();
		events.exportResources(true, true, "export", "user", new JsonArray(), folder.getRoot().getAbsolutePath(), "fr",
				"host", result -> {
					context.assertTrue(result.isOk());
					context.assertEquals(1, service.requests.size());
					context.assertEquals(Arrays.asList("Autre wiki", "Documents", "Mon wiki"), sortedNames(dir));
					async.complete();
				});
	}

	@Test
	public void failedExportIsPassedOnAsIs(final TestContext context) throws IOException {
		final File dir = exportFolder();
		service.host(ID_1, WIKI, FakeExercicesService.packageOf("quiz", 100));
		delegateExportsInto(dir, false);

		final Async async = context.async();
		events.exportResources(new JsonArray().add(WIKI), true, true, "export", "user", new JsonArray(),
				folder.getRoot().getAbsolutePath(), "fr", "host", result -> {
					context.assertFalse(result.isOk());
					context.assertTrue(service.requests.isEmpty());
					async.complete();
				});
	}

	/** An archive of WIKI with two exercises, and a package of a wiki that was not imported. */
	private File importFolder(final Buffer pkg1, final Buffer pkg2) throws IOException {
		final File dir = folder.newFolder("import");
		write(new File(dir, "Mon wiki"), new JsonObject().put("_id", WIKI).toBuffer());
		write(new File(dir, "exercice_" + WIKI + "_" + ID_1 + ".h5p"), pkg1);
		write(new File(dir, "exercice_" + WIKI + "_" + ID_2 + ".h5p"), pkg2);
		write(new File(dir, "exercice_" + OTHER_WIKI + "_" + FOREIGN + ".h5p"), FakeExercicesService.packageOf("other", 10));
		return dir;
	}

	private JsonObject delegateImports(final String oldWikiId, final String newWikiId) {
		final JsonObject report = new JsonObject()
				.put("resourcesNumber", "1")
				.put("resourcesIdsMap", new JsonObject().put("wiki", new JsonObject().put(oldWikiId, newWikiId)));
		doAnswer(invocation -> {
			final Handler<JsonObject> handler = invocation.getArgument(8);
			handler.handle(report);
			return null;
		}).when(delegate).importResources(anyString(), anyString(), anyString(), anyString(), anyString(),
				anyString(), anyString(), anyBoolean(), any());
		return report;
	}

	@Test
	public void duplicationRecreatesTheExercisesAndReplacesTheirIds(final TestContext context) throws IOException {
		final Buffer pkg1 = FakeExercicesService.packageOf("quiz", 2 * CHUNK + 3);
		final Buffer pkg2 = FakeExercicesService.packageOf("unknown library", 50);
		service.rejected.add(pkg2.toString());
		final File dir = importFolder(pkg1, pkg2);
		final JsonObject report = delegateImports(WIKI, NEW_WIKI);
		storedWiki = new JsonObject().put("_id", NEW_WIKI).put("pages", new JsonArray()
				.add(page("p1", ID_1, ID_2))
				.add(page("p2")));

		final Async async = context.async();
		events.importResources("import", "importer", "login", "Importer", dir.getAbsolutePath(), "fr", "host", true,
				result -> {
					context.assertEquals(report, result);
					// one exercise imported for the new wiki and the importer, chunk by chunk
					final List<JsonObject> imports = service.requests(ExercicesArchiveClient.IMPORT_SUBJECT);
					context.assertEquals(2, imports.size());
					for (final JsonObject imported : imports) {
						context.assertEquals("importer", imported.getString("userId"));
						context.assertEquals(NEW_WIKI, imported.getString("resourceId"));
						context.assertEquals("wiki", imported.getString("application"));
					}
					context.assertEquals(4, service.requests(ExercicesArchiveClient.UPLOAD_SUBJECT).size());
					String newId = null;
					for (final String activityId : service.hosts.keySet()) {
						if (NEW_WIKI.equals(service.hosts.get(activityId))) {
							context.assertNull(newId);
							newId = activityId;
						}
					}
					context.assertEquals(pkg1, service.packages.get(newId));

					// the page holding the exercises only, the rejected one keeps its id
					final List<JsonObject> updates = new ArrayList<>();
					for (final JsonObject request : mongoRequests) {
						if ("update".equals(request.getString("action"))) {
							updates.add(request);
						}
					}
					context.assertEquals(1, updates.size());
					final JsonObject criteria = updates.get(0).getJsonObject("criteria");
					context.assertTrue(criteria.encode().contains(NEW_WIKI));
					context.assertTrue(criteria.encode().contains("p1"));
					final JsonObject set = updates.get(0).getJsonObject("objNew").getJsonObject("$set");
					final JsonObject expected = page("p1", newId, ID_2);
					context.assertEquals(expected.getString("content"), set.getString("pages.$.content"));
					context.assertEquals(expected.getJsonObject("jsonContent"), set.getJsonObject("pages.$.jsonContent"));
					context.assertFalse(updates.get(0).getJsonObject("objNew").encode().contains(ID_1));
					// only if the page has not changed since it was read
					final JsonObject read = storedWiki.getJsonArray("pages").getJsonObject(0);
					context.assertEquals(new JsonObject().put("_id", NEW_WIKI).put("pages", new JsonObject()
							.put("$elemMatch", new JsonObject().put("_id", "p1").put("content", read.getString("content"))
									.put("modified", read.getValue("modified")))), criteria);
					// dated as any page update, and told to the explorer
					context.assertTrue(set.getValue("pages.$.modified") instanceof JsonObject);
					context.assertEquals(set.getValue("pages.$.modified"), set.getValue("modified"));
					verify(explorer).tryReindex(any(), argThat(request -> request.getIds().equals(
							Collections.singleton(NEW_WIKI))), anyInt(), anyInt());
					async.complete();
				});
	}

	@Test
	public void importWithoutReplyInTimeOnlyGivesUpThatExercise(final TestContext context) throws IOException {
		final File dir = importFolder(FakeExercicesService.packageOf("quiz", 10), FakeExercicesService.packageOf("quiz2", 10));
		delegateImports(WIKI, NEW_WIKI);
		storedWiki = new JsonObject().put("_id", NEW_WIKI).put("pages", new JsonArray().add(page("p1", ID_1, ID_2)));
		final int[] imports = {0};
		// the first import gets no reply in time, the next one goes on
		final ExercicesNats slowFirstImport = (subject, message, timeout) ->
				ExercicesArchiveClient.IMPORT_SUBJECT.equals(subject) && imports[0]++ == 0
						? io.vertx.core.Future.failedFuture(new ExercicesTimeoutException("no reply in time", null))
						: service.request(subject, message, timeout);
		events = new ExercicesArchiveRepositoryEvents(delegate,
				new ExercicesArchiveClient(slowFirstImport, vertx.fileSystem(), 1000L, 5000L, 10L * CHUNK), "wiki", vertx.fileSystem(),
				MongoDb.getInstance(), 200, 60000L, System::currentTimeMillis, explorer);

		final Async async = context.async();
		events.importResources("import", "importer", "login", "Importer", dir.getAbsolutePath(), "fr", "host", false,
				result -> {
					context.assertEquals(2, imports[0]);
					context.assertEquals(1, service.hosts.size());
					final String newId = service.hosts.keySet().iterator().next();
					final String set = updates().get(0).getJsonObject("objNew").getJsonObject("$set").encode();
					context.assertTrue(set.contains(newId));
					context.assertTrue(set.contains(ID_1) ^ set.contains(ID_2));
					async.complete();
				});
	}

	private List<JsonObject> updates() {
		final List<JsonObject> updates = new ArrayList<>();
		for (final JsonObject request : mongoRequests) {
			if ("update".equals(request.getString("action"))) {
				updates.add(request);
			}
		}
		return updates;
	}

	@Test
	public void wikiNotImportedHasItsPackagesIgnored(final TestContext context) throws IOException {
		final File dir = importFolder(FakeExercicesService.packageOf("quiz", 10), FakeExercicesService.packageOf("quiz2", 10));
		delegateImports("3f1c7c2a-0d4e-4c3b-9a43-555555555555", NEW_WIKI);

		final Async async = context.async();
		events.importResources("import", "importer", "login", "Importer", dir.getAbsolutePath(), "fr", "host", false,
				result -> {
					context.assertTrue(service.requests.isEmpty());
					context.assertTrue(mongoRequests.isEmpty());
					async.complete();
				});
	}

	@Test
	public void importWithoutTheServiceKeepsTheIdsAndAnswers(final TestContext context) throws IOException {
		final File dir = importFolder(FakeExercicesService.packageOf("quiz", 10), FakeExercicesService.packageOf("quiz2", 10));
		final JsonObject report = delegateImports(WIKI, NEW_WIKI);
		storedWiki = new JsonObject().put("_id", NEW_WIKI).put("pages", new JsonArray().add(page("p1", ID_1, ID_2)));
		service.unavailable = true;

		final Async async = context.async();
		events.importResources("import", "importer", "login", "Importer", dir.getAbsolutePath(), "fr", "host", false,
				result -> {
					context.assertEquals(report, result);
					context.assertEquals(1, service.requests.size());
					context.assertTrue(updates().isEmpty());
					async.complete();
				});
	}

	/** Events whose clock moves one second forward on each request to the service. */
	private ExercicesArchiveRepositoryEvents slowEvents(final long timeLimit) {
		final long[] now = {0};
		final ExercicesNats slow = (subject, message, timeout) -> {
			now[0] += 1000;
			return service.request(subject, message, timeout);
		};
		return new ExercicesArchiveRepositoryEvents(delegate,
				new ExercicesArchiveClient(slow, vertx.fileSystem(), 1000L, 5000L, 10L * CHUNK), "wiki", vertx.fileSystem(),
				MongoDb.getInstance(), 200, timeLimit, () -> now[0], explorer);
	}

	@Test
	public void importGivesUpTheExercisesLeftAtTheTimeLimit(final TestContext context) throws IOException {
		final File dir = importFolder(FakeExercicesService.packageOf("quiz", 10), FakeExercicesService.packageOf("quiz2", 10));
		final JsonObject report = delegateImports(WIKI, NEW_WIKI);
		storedWiki = new JsonObject().put("_id", NEW_WIKI).put("pages", new JsonArray().add(page("p1", ID_1, ID_2)));
		// the first exercise (an upload and an import) takes 2 s out of 1.5 s
		events = slowEvents(1500L);

		final Async async = context.async();
		events.importResources("import", "importer", "login", "Importer", dir.getAbsolutePath(), "fr", "host", false,
				result -> {
					context.assertEquals(report, result);
					context.assertEquals(1, service.requests(ExercicesArchiveClient.IMPORT_SUBJECT).size());
					final String set = updates().get(0).getJsonObject("objNew").getJsonObject("$set").encode();
					context.assertFalse(set.contains(ID_1));
					context.assertTrue(set.contains(ID_2));
					async.complete();
				});
	}

	@Test
	public void exportGivesUpTheExercisesLeftAtTheTimeLimit(final TestContext context) throws IOException {
		final File dir = exportFolder();
		service.host(ID_1, WIKI, FakeExercicesService.packageOf("quiz", 100));
		service.host(ID_2, WIKI_2, FakeExercicesService.packageOf("dictation", 100));
		delegateExportsInto(dir, true);
		events = slowEvents(500L);

		final Async async = context.async();
		events.exportResources(new JsonArray().add(WIKI).add(WIKI_2), true, true, "export", "user", new JsonArray(),
				folder.getRoot().getAbsolutePath(), "fr", "host", result -> {
					context.assertTrue(result.isOk());
					context.assertEquals(1, service.requests.size());
					async.complete();
				});
	}

	@Test
	public void pageChangedMeanwhileIsReadAgainBeforeItsIdsAreReplaced(final TestContext context) throws IOException {
		final File dir = importFolder(FakeExercicesService.packageOf("quiz", 10), FakeExercicesService.packageOf("quiz2", 10));
		delegateImports(WIKI, NEW_WIKI);
		storedWiki = new JsonObject().put("_id", NEW_WIKI).put("pages", new JsonArray().add(page("p1", ID_1)));
		// edited between the read and the update: the update finds nothing
		final JsonObject edited = page("p1", ID_1).put("content", block(ID_1) + "<p>edited</p>")
				.put("modified", new JsonObject().put("$date", 1700000000000L));
		updated.add(0);
		afterUpdate = () -> storedWiki = new JsonObject().put("_id", NEW_WIKI).put("pages", new JsonArray().add(edited));

		final Async async = context.async();
		events.importResources("import", "importer", "login", "Importer", dir.getAbsolutePath(), "fr", "host", false,
				result -> {
					final String newId = service.hosts.keySet().iterator().next();
					final List<JsonObject> updates = updates();
					context.assertEquals(2, updates.size());
					final JsonObject retried = updates.get(1);
					context.assertEquals(block(ID_1) + "<p>edited</p>", retried.getJsonObject("criteria")
							.getJsonObject("pages").getJsonObject("$elemMatch").getString("content"));
					context.assertEquals(new JsonObject().put("$date", 1700000000000L), retried.getJsonObject("criteria")
							.getJsonObject("pages").getJsonObject("$elemMatch").getValue("modified"));
					context.assertEquals(block(newId) + "<p>edited</p>",
							retried.getJsonObject("objNew").getJsonObject("$set").getString("pages.$.content"));
					async.complete();
				});
	}

	@Test
	public void pageThatKeepsChangingKeepsItsIds(final TestContext context) throws IOException {
		final File dir = importFolder(FakeExercicesService.packageOf("quiz", 10), FakeExercicesService.packageOf("quiz2", 10));
		delegateImports(WIKI, NEW_WIKI);
		storedWiki = new JsonObject().put("_id", NEW_WIKI).put("pages", new JsonArray().add(page("p1", ID_1)));
		updated.add(0);
		updated.add(0);

		final Async async = context.async();
		events.importResources("import", "importer", "login", "Importer", dir.getAbsolutePath(), "fr", "host", false,
				result -> {
					// read, update refused, read again, update refused: given up, nothing to reindex
					context.assertEquals(2, updates().size());
					verify(explorer, never()).tryReindex(any(), any(), anyInt(), anyInt());
					async.complete();
				});
	}

	@Test
	public void wikiMissingAfterItsImportGetsNoExercise(final TestContext context) throws IOException {
		final File dir = importFolder(FakeExercicesService.packageOf("quiz", 10), FakeExercicesService.packageOf("quiz2", 10));
		delegateImports(WIKI, NEW_WIKI);
		// its insertion failed: in the report, not in the database
		storedWiki = null;

		final Async async = context.async();
		events.importResources("import", "importer", "login", "Importer", dir.getAbsolutePath(), "fr", "host", false,
				result -> {
					context.assertTrue(service.requests.isEmpty());
					context.assertTrue(updates().isEmpty());
					async.complete();
				});
	}

	@Test
	public void packageInNoPageIsNotImported(final TestContext context) throws IOException {
		final File dir = importFolder(FakeExercicesService.packageOf("quiz", 10), FakeExercicesService.packageOf("quiz2", 10));
		delegateImports(WIKI, NEW_WIKI);
		// the archive carries a package of ID_2, which no page holds
		storedWiki = new JsonObject().put("_id", NEW_WIKI).put("pages", new JsonArray().add(page("p1", ID_1)));

		final Async async = context.async();
		events.importResources("import", "importer", "login", "Importer", dir.getAbsolutePath(), "fr", "host", false,
				result -> {
					context.assertEquals(1, service.requests(ExercicesArchiveClient.IMPORT_SUBJECT).size());
					context.assertEquals(1, service.hosts.size());
					context.assertEquals(1, updates().size());
					async.complete();
				});
	}

	@Test
	public void noMoreExercisesThanTheLimitPerWiki(final TestContext context) throws IOException {
		final File dir = importFolder(FakeExercicesService.packageOf("quiz", 10), FakeExercicesService.packageOf("quiz2", 10));
		delegateImports(WIKI, NEW_WIKI);
		storedWiki = new JsonObject().put("_id", NEW_WIKI).put("pages", new JsonArray().add(page("p1", ID_1, ID_2)));
		events = new ExercicesArchiveRepositoryEvents(delegate,
				new ExercicesArchiveClient(service, vertx.fileSystem(), 1000L, 5000L, 10L * CHUNK), "wiki", vertx.fileSystem(),
				MongoDb.getInstance(), 1, 60000L, System::currentTimeMillis, explorer);

		final Async async = context.async();
		events.importResources("import", "importer", "login", "Importer", dir.getAbsolutePath(), "fr", "host", false,
				result -> {
					// the first exercise of the pages only
					context.assertEquals(1, service.requests(ExercicesArchiveClient.IMPORT_SUBJECT).size());
					final String set = updates().get(0).getJsonObject("objNew").getJsonObject("$set").encode();
					context.assertFalse(set.contains(ID_1));
					context.assertTrue(set.contains(ID_2));
					async.complete();
				});
	}

	@Test
	public void importedWikiIdsComeFromTheWikiCollection() {
		final JsonObject report = new JsonObject().put("resourcesIdsMap", new JsonObject()
				.put("wiki", new JsonObject().put("a", "a").put("b", "b-duplicate"))
				.put("wikiRevisions", new JsonObject().put("r", "r")));
		org.junit.Assert.assertEquals("{a=a, b=b-duplicate}",
				ExercicesArchiveRepositoryEvents.importedWikiIds(report, "wiki").toString());
		org.junit.Assert.assertTrue(ExercicesArchiveRepositoryEvents.importedWikiIds(
				new JsonObject().put("resourcesIdsMap", new JsonObject()), "wiki").isEmpty());
		org.junit.Assert.assertTrue(ExercicesArchiveRepositoryEvents.importedWikiIds(null, "wiki").isEmpty());
	}

	private static List<String> sortedNames(final File dir) {
		final String[] names = dir.list();
		final List<String> sorted = new ArrayList<>(names == null ? new ArrayList<>() : Arrays.asList(names));
		sorted.sort(String::compareTo);
		return sorted;
	}
}
