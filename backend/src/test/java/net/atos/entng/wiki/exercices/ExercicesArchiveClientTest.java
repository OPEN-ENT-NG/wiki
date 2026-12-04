package net.atos.entng.wiki.exercices;

import io.vertx.core.AsyncResult;
import io.vertx.core.Vertx;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.unit.TestContext;
import io.vertx.ext.unit.junit.VertxUnitRunner;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Base64;
import java.util.List;
import java.util.function.UnaryOperator;

@RunWith(VertxUnitRunner.class)
public class ExercicesArchiveClientTest {
	private static final String WIKI = "3f1c7c2a-0d4e-4c3b-9a43-111111111111";
	private static final String OTHER_WIKI = "3f1c7c2a-0d4e-4c3b-9a43-222222222222";
	private static final String ACTIVITY = "0b6f9a4e-1c1d-4d8e-9a55-3f2b8c7d6e01";
	private static final int CHUNK = ExercicesArchiveClient.CHUNK_SIZE;

	@Rule
	public final TemporaryFolder folder = new TemporaryFolder();

	private Vertx vertx;
	private FakeExercicesService service;
	private ExercicesArchiveClient client;
	private File target;

	@Before
	public void setUp() {
		vertx = Vertx.vertx();
		service = new FakeExercicesService();
		client = client(service);
		target = new File(folder.getRoot(), "exercice.h5p");
	}

	@After
	public void tearDown(final TestContext context) {
		vertx.close().onComplete(context.asyncAssertSuccess());
	}

	private ExercicesArchiveClient client(final ExercicesNats nats) {
		return new ExercicesArchiveClient(nats, vertx.fileSystem(), 1000L, 5000L, 10L * CHUNK);
	}

	/** The service, with its replies modified. */
	private ExercicesArchiveClient lying(final UnaryOperator<JsonObject> change) {
		return client((subject, message, timeout) -> service.request(subject, message, timeout).map(change::apply));
	}

	private String path() {
		return target.getAbsolutePath();
	}

	private static Buffer read(final File file) {
		try {
			return Buffer.buffer(Files.readAllBytes(file.toPath()));
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	private static File write(final File file, final Buffer content) throws IOException {
		Files.write(file.toPath(), content.getBytes());
		return file;
	}

	/** The fake service answers at once: the future is already complete. */
	private static <T> T result(final AsyncResult<T> future) {
		if (future.failed()) {
			throw new AssertionError("failed: " + future.cause().getMessage(), future.cause());
		}
		return future.result();
	}

	// ------------------------------------------------------------------------------------------
	// Export
	// ------------------------------------------------------------------------------------------

	@Test
	public void exportWritesEveryChunkToTheFile(final TestContext context) {
		final Buffer pkg = FakeExercicesService.packageOf("quiz", 2 * CHUNK + 1000);
		service.host(ACTIVITY, WIKI, pkg);

		client.exportPackage(ACTIVITY, WIKI, path()).onComplete(context.asyncAssertSuccess(written -> {
			context.assertTrue(written);
			context.assertEquals(pkg, read(target));
			final List<JsonObject> requests = service.requests(ExercicesArchiveClient.EXPORT_SUBJECT);
			context.assertEquals(3, requests.size());
			context.assertEquals(new JsonObject().put("activityId", ACTIVITY).put("application", "wiki")
					.put("resourceId", WIKI).put("offset", 0L), requests.get(0));
			context.assertEquals((long) CHUNK, requests.get(1).getLong("offset"));
			context.assertEquals(2L * CHUNK, requests.get(2).getLong("offset"));
			context.assertEquals(1000L, service.requests.get(0).getLong("timeout"));
		}));
	}

	@Test
	public void exportOfAnExerciseHostedElsewhereWritesNothing(final TestContext context) {
		service.host(ACTIVITY, OTHER_WIKI, FakeExercicesService.packageOf("quiz", 100));
		client.exportPackage(ACTIVITY, WIKI, path()).onComplete(context.asyncAssertSuccess(written -> {
			context.assertFalse(written);
			context.assertFalse(target.exists());
		}));
	}

	@Test
	public void exportStartsAgainOnceWhenThePackageChanges(final TestContext context) {
		final Buffer before = FakeExercicesService.packageOf("before", 2 * CHUNK + 10);
		final Buffer after = FakeExercicesService.packageOf("after", 2 * CHUNK + 20);
		service.host(ACTIVITY, WIKI, before);
		final int[] exports = {0};
		// modified while its second chunk is read
		service.onExport = () -> {
			if (++exports[0] == 2) {
				service.packages.put(ACTIVITY, after);
			}
		};

		client.exportPackage(ACTIVITY, WIKI, path()).onComplete(context.asyncAssertSuccess(written -> {
			context.assertEquals(after, read(target));
			// 2 requests for the first attempt, 3 for the second
			context.assertEquals(5, exports[0]);
		}));
	}

	@Test
	public void exportGivesUpWhenThePackageKeepsChanging(final TestContext context) {
		service.host(ACTIVITY, WIKI, FakeExercicesService.packageOf("v0", 2 * CHUNK));
		final int[] exports = {0};
		service.onExport = () -> {
			exports[0]++;
			service.packages.put(ACTIVITY, FakeExercicesService.packageOf("v" + exports[0], 2 * CHUNK));
		};

		client.exportPackage(ACTIVITY, WIKI, path()).onComplete(context.asyncAssertFailure(e -> {
			context.assertEquals(4, exports[0]);
			context.assertFalse(target.exists());
		}));
	}

	@Test
	public void exerciseGoneDuringTheDownloadIsAFailure(final TestContext context) {
		service.host(ACTIVITY, WIKI, FakeExercicesService.packageOf("quiz", 2 * CHUNK));
		service.onExport = () -> {
			if (service.requests.size() == 2) {
				service.packages.remove(ACTIVITY);
			}
		};

		client.exportPackage(ACTIVITY, WIKI, path()).onComplete(context.asyncAssertFailure(e -> {
			context.assertTrue(e.getMessage().contains("gone"));
			context.assertFalse(target.exists());
		}));
	}

	@Test
	public void exportRefusesATooLargePackageBeforeWritingAnything(final TestContext context) {
		service.host(ACTIVITY, WIKI, FakeExercicesService.packageOf("big", 10 * CHUNK + 1));
		client.exportPackage(ACTIVITY, WIKI, path()).onComplete(context.asyncAssertFailure(e -> {
			context.assertEquals(1, service.requests.size());
			context.assertFalse(target.exists());
		}));
	}

	@Test
	public void exportRefusesAnEmptyPackage(final TestContext context) {
		service.host(ACTIVITY, WIKI, Buffer.buffer());
		client.exportPackage(ACTIVITY, WIKI, path()).onComplete(context.asyncAssertFailure(e ->
				context.assertFalse(target.exists())));
	}

	@Test
	public void exportRefusesAChunkOverTheChunkSize(final TestContext context) {
		final Buffer pkg = FakeExercicesService.packageOf("quiz", 2 * CHUNK);
		service.host(ACTIVITY, WIKI, pkg);
		lying(reply -> reply.put("data", Base64.getEncoder().encodeToString(pkg.getBytes(0, CHUNK + 1))))
				.exportPackage(ACTIVITY, WIKI, path()).onComplete(context.asyncAssertFailure(e ->
						context.assertFalse(target.exists())));
	}

	@Test
	public void exportRefusesAReplyWithoutSha256(final TestContext context) {
		service.host(ACTIVITY, WIKI, FakeExercicesService.packageOf("quiz", 100));
		lying(reply -> {
			reply.remove("sha256");
			return reply;
		}).exportPackage(ACTIVITY, WIKI, path()).onComplete(context.asyncAssertFailure(e ->
				context.assertFalse(target.exists())));
	}

	@Test
	public void exportRefusesAChunkAtTheWrongOffset(final TestContext context) {
		service.host(ACTIVITY, WIKI, FakeExercicesService.packageOf("quiz", 2 * CHUNK));
		client((subject, message, timeout) -> service.request(subject, message.copy().put("offset", 0), timeout))
				.exportPackage(ACTIVITY, WIKI, path()).onComplete(context.asyncAssertFailure(e ->
						context.assertFalse(target.exists())));
	}

	@Test
	public void exportNeverReplacesAnExistingFile(final TestContext context) throws IOException {
		final Buffer wikiDocument = Buffer.buffer("{\"_id\":\"a wiki document\"}");
		write(target, wikiDocument);
		service.host(ACTIVITY, WIKI, FakeExercicesService.packageOf("quiz", 100));
		client.exportPackage(ACTIVITY, WIKI, path()).onComplete(context.asyncAssertFailure(e ->
				context.assertEquals(wikiDocument, read(target))));
	}

	// ------------------------------------------------------------------------------------------
	// Import
	// ------------------------------------------------------------------------------------------

	@Test
	public void importUploadsTheChunksThenImportsForTheWikiAndTheImporter(final TestContext context) {
		final Buffer pkg = FakeExercicesService.packageOf("quiz", 2 * CHUNK + 7);

		final String activityId = result(client.importPackage(pkg, WIKI, "importer"));

		context.assertTrue(ExercicesActivityIds.isActivityId(activityId));
		context.assertEquals(pkg, service.packages.get(activityId));
		context.assertEquals(WIKI, service.hosts.get(activityId));
		final List<JsonObject> uploads = service.requests(ExercicesArchiveClient.UPLOAD_SUBJECT);
		context.assertEquals(3, uploads.size());
		final String uploadId = uploads.get(0).getString("uploadId");
		for (int i = 0; i < 3; i++) {
			context.assertEquals(uploadId, uploads.get(i).getString("uploadId"));
			context.assertEquals(i, uploads.get(i).getInteger("index"));
			context.assertTrue(Base64.getDecoder().decode(uploads.get(i).getString("data")).length <= CHUNK);
		}
		final JsonObject imported = service.requests(ExercicesArchiveClient.IMPORT_SUBJECT).get(0);
		context.assertEquals(new JsonObject()
				.put("uploadId", uploadId)
				.put("chunks", 3)
				.put("size", pkg.length())
				.put("sha256", FakeExercicesService.sha256(pkg))
				.put("userId", "importer")
				.put("application", "wiki")
				.put("resourceId", WIKI), imported);
		context.assertEquals(5000L, service.requests.get(service.requests.size() - 1).getLong("timeout"));
	}

	@Test
	public void importOfAPackageFile(final TestContext context) throws IOException {
		final Buffer pkg = FakeExercicesService.packageOf("quiz", CHUNK + 1);
		write(target, pkg);
		client.importPackageFile(path(), WIKI, "importer").onComplete(context.asyncAssertSuccess(activityId ->
				context.assertEquals(pkg, service.packages.get(activityId))));
	}

	@Test
	public void importRefusesFilesThatAreNotPackagesWithoutSendingThem(final TestContext context) throws IOException {
		final File empty = write(folder.newFile("empty.h5p"), Buffer.buffer());
		final File tooLarge = write(folder.newFile("large.h5p"), FakeExercicesService.packageOf("big", 10 * CHUNK + 1));
		final File json = write(folder.newFile("wiki.h5p"), Buffer.buffer("{\"_id\":\"wiki\"}"));
		final File directory = folder.newFolder("folder.h5p");
		final File link = new File(folder.getRoot(), "link.h5p");
		Files.createSymbolicLink(link.toPath(),
				write(folder.newFile("elsewhere.h5p"), FakeExercicesService.packageOf("quiz", 10)).toPath());

		for (final File file : new File[]{empty, tooLarge, json, directory, link}) {
			client.importPackageFile(file.getAbsolutePath(), WIKI, "importer").onComplete(context.asyncAssertFailure(e ->
					context.assertTrue(service.requests.isEmpty(), file.getName())));
		}
	}

	@Test
	public void rejectedImportFails(final TestContext context) {
		final Buffer pkg = FakeExercicesService.packageOf("unknown library", 100);
		service.rejected.add(pkg.toString());

		final AsyncResult<String> imported = client.importPackage(pkg, WIKI, "importer");

		context.assertTrue(imported.failed());
		context.assertTrue(imported.cause().getMessage().contains("library-not-installed"));
	}

	@Test
	public void emptyOrTooLargePackageIsNotSent(final TestContext context) {
		context.assertTrue(client.importPackage(Buffer.buffer(), WIKI, "importer").failed());
		context.assertTrue(client.importPackage(FakeExercicesService.packageOf("big", 10 * CHUNK + 1), WIKI, "importer")
				.failed());
		context.assertTrue(service.requests.isEmpty());
	}

	// ------------------------------------------------------------------------------------------
	// Failures of the service
	// ------------------------------------------------------------------------------------------

	@Test
	public void chunkWithoutReplyInTimeMeansUnavailable(final TestContext context) {
		service.host(ACTIVITY, WIKI, FakeExercicesService.packageOf("quiz", 100));
		service.timeouts.add(ExercicesArchiveClient.EXPORT_SUBJECT);
		service.timeouts.add(ExercicesArchiveClient.UPLOAD_SUBJECT);
		client.exportPackage(ACTIVITY, WIKI, path()).onComplete(context.asyncAssertFailure(e ->
				context.assertTrue(e instanceof ExercicesUnavailableException)));
		context.assertTrue(client.importPackage(FakeExercicesService.packageOf("quiz", 10), WIKI, "importer").cause()
				instanceof ExercicesUnavailableException);
	}

	@Test
	public void importWithoutReplyInTimeOnlyFailsThisExercise(final TestContext context) {
		service.timeouts.add(ExercicesArchiveClient.IMPORT_SUBJECT);
		final Throwable cause = client.importPackage(FakeExercicesService.packageOf("quiz", 10), WIKI, "importer").cause();
		context.assertTrue(cause instanceof ExercicesTimeoutException);
		context.assertFalse(cause instanceof ExercicesUnavailableException);
	}

	@Test
	public void unavailableServiceFailsAsUnavailable(final TestContext context) {
		service.unavailable = true;
		client.exportPackage(ACTIVITY, WIKI, path()).onComplete(context.asyncAssertFailure(e ->
				context.assertTrue(e instanceof ExercicesUnavailableException)));
		context.assertTrue(client.importPackage(FakeExercicesService.packageOf("quiz", 10), WIKI, "importer").cause()
				instanceof ExercicesUnavailableException);
	}
}
