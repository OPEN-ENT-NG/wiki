package net.atos.entng.wiki.exercices;

import io.vertx.core.AsyncResult;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.json.JsonObject;
import org.junit.Before;
import org.junit.Test;

import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ExercicesArchiveClientTest {
	private static final String WIKI = "3f1c7c2a-0d4e-4c3b-9a43-111111111111";
	private static final String OTHER_WIKI = "3f1c7c2a-0d4e-4c3b-9a43-222222222222";
	private static final String ACTIVITY = "0b6f9a4e-1c1d-4d8e-9a55-3f2b8c7d6e01";
	private static final int CHUNK = ExercicesArchiveClient.CHUNK_SIZE;

	private FakeExercicesService service;
	private ExercicesArchiveClient client;

	@Before
	public void setUp() {
		service = new FakeExercicesService();
		client = new ExercicesArchiveClient(service, 1000L, 5000L, 10L * CHUNK);
	}

	/** The fake service answers at once: every future is already complete. */
	private static <T> T result(final AsyncResult<T> future) {
		assertTrue("completed", future != null);
		if (future.failed()) {
			throw new AssertionError("failed: " + future.cause().getMessage(), future.cause());
		}
		return future.result();
	}

	@Test
	public void exportReadsEveryChunkOfThePackage() {
		final Buffer pkg = FakeExercicesService.packageOf("quiz", 2 * CHUNK + 1000);
		service.host(ACTIVITY, WIKI, pkg);

		final Optional<Buffer> exported = result(client.exportPackage(ACTIVITY, WIKI));

		assertEquals(pkg, exported.get());
		final List<JsonObject> requests = service.requests(ExercicesArchiveClient.EXPORT_SUBJECT);
		assertEquals(3, requests.size());
		assertEquals(new JsonObject().put("activityId", ACTIVITY).put("application", "wiki").put("resourceId", WIKI)
				.put("offset", 0L), requests.get(0));
		assertEquals(Long.valueOf(CHUNK), requests.get(1).getLong("offset"));
		assertEquals(Long.valueOf(2L * CHUNK), requests.get(2).getLong("offset"));
		assertEquals(Long.valueOf(1000L), service.requests.get(0).getLong("timeout"));
	}

	@Test
	public void exportOfAnExerciseHostedElsewhereIsEmpty() {
		service.host(ACTIVITY, OTHER_WIKI, FakeExercicesService.packageOf("quiz", 100));
		assertFalse(result(client.exportPackage(ACTIVITY, WIKI)).isPresent());
		assertFalse(result(client.exportPackage("0b6f9a4e-1c1d-4d8e-9a55-3f2b8c7d6e99", WIKI)).isPresent());
	}

	@Test
	public void exportStartsAgainOnceWhenThePackageChanges() {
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

		assertEquals(after, result(client.exportPackage(ACTIVITY, WIKI)).get());
		// 2 requests for the first attempt, 3 for the second
		assertEquals(5, exports[0]);
	}

	@Test
	public void exportGivesUpWhenThePackageKeepsChanging() {
		service.host(ACTIVITY, WIKI, FakeExercicesService.packageOf("v0", 2 * CHUNK));
		final int[] exports = {0};
		service.onExport = () -> {
			exports[0]++;
			service.packages.put(ACTIVITY, FakeExercicesService.packageOf("v" + exports[0], 2 * CHUNK));
		};

		assertTrue(client.exportPackage(ACTIVITY, WIKI).failed());
		assertEquals(4, exports[0]);
	}

	@Test
	public void exportRefusesATooLargePackage() {
		service.host(ACTIVITY, WIKI, FakeExercicesService.packageOf("big", 10 * CHUNK + 1));
		assertTrue(client.exportPackage(ACTIVITY, WIKI).failed());
		assertEquals(1, service.requests.size());
	}

	@Test
	public void exportRefusesAChunkAtTheWrongOffset() {
		final ExercicesArchiveClient lying = new ExercicesArchiveClient((subject, message, timeout) ->
				service.request(subject, message.copy().put("offset", 0), timeout), 1000L, 5000L, 10L * CHUNK);
		service.host(ACTIVITY, WIKI, FakeExercicesService.packageOf("quiz", 2 * CHUNK));
		assertTrue(lying.exportPackage(ACTIVITY, WIKI).failed());
	}

	@Test
	public void importUploadsTheChunksThenImportsForTheWikiAndTheImporter() {
		final Buffer pkg = FakeExercicesService.packageOf("quiz", 2 * CHUNK + 7);

		final String activityId = result(client.importPackage(pkg, WIKI, "importer"));

		assertTrue(ExercicesActivityIds.isActivityId(activityId));
		assertEquals(pkg, service.packages.get(activityId));
		assertEquals(WIKI, service.hosts.get(activityId));
		final List<JsonObject> uploads = service.requests(ExercicesArchiveClient.UPLOAD_SUBJECT);
		assertEquals(3, uploads.size());
		final String uploadId = uploads.get(0).getString("uploadId");
		for (int i = 0; i < 3; i++) {
			assertEquals(uploadId, uploads.get(i).getString("uploadId"));
			assertEquals(Integer.valueOf(i), uploads.get(i).getInteger("index"));
			assertTrue(Base64.getDecoder().decode(uploads.get(i).getString("data")).length <= CHUNK);
		}
		final JsonObject imported = service.requests(ExercicesArchiveClient.IMPORT_SUBJECT).get(0);
		assertEquals(new JsonObject()
				.put("uploadId", uploadId)
				.put("chunks", 3)
				.put("size", pkg.length())
				.put("sha256", FakeExercicesService.sha256(pkg))
				.put("userId", "importer")
				.put("application", "wiki")
				.put("resourceId", WIKI), imported);
		assertEquals(Long.valueOf(5000L), service.requests.get(service.requests.size() - 1).getLong("timeout"));
	}

	@Test
	public void rejectedImportFails() {
		final Buffer pkg = FakeExercicesService.packageOf("unknown library", 100);
		service.rejected.add(pkg.toString());

		final AsyncResult<String> imported = client.importPackage(pkg, WIKI, "importer");

		assertTrue(imported.failed());
		assertTrue(imported.cause().getMessage().contains("library-not-installed"));
	}

	@Test
	public void emptyOrTooLargePackageIsNotSent() {
		assertTrue(client.importPackage(Buffer.buffer(), WIKI, "importer").failed());
		assertTrue(client.importPackage(FakeExercicesService.packageOf("big", 10 * CHUNK + 1), WIKI, "importer").failed());
		assertTrue(service.requests.isEmpty());
	}

	@Test
	public void chunkWithoutReplyInTimeMeansUnavailable() {
		service.host(ACTIVITY, WIKI, FakeExercicesService.packageOf("quiz", 100));
		service.timeouts.add(ExercicesArchiveClient.EXPORT_SUBJECT);
		service.timeouts.add(ExercicesArchiveClient.UPLOAD_SUBJECT);
		assertTrue(client.exportPackage(ACTIVITY, WIKI).cause() instanceof ExercicesUnavailableException);
		assertTrue(client.importPackage(FakeExercicesService.packageOf("quiz", 10), WIKI, "importer").cause()
				instanceof ExercicesUnavailableException);
	}

	@Test
	public void importWithoutReplyInTimeOnlyFailsThisExercise() {
		service.timeouts.add(ExercicesArchiveClient.IMPORT_SUBJECT);
		final Throwable cause = client.importPackage(FakeExercicesService.packageOf("quiz", 10), WIKI, "importer").cause();
		assertTrue(cause instanceof ExercicesTimeoutException);
		assertFalse(cause instanceof ExercicesUnavailableException);
	}

	@Test
	public void unavailableServiceFailsAsUnavailable() {
		service.unavailable = true;
		assertTrue(client.exportPackage(ACTIVITY, WIKI).cause() instanceof ExercicesUnavailableException);
		assertTrue(client.importPackage(FakeExercicesService.packageOf("quiz", 10), WIKI, "importer").cause()
				instanceof ExercicesUnavailableException);
	}
}
