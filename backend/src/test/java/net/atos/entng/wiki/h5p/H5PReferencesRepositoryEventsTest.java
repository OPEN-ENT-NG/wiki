package net.atos.entng.wiki.h5p;

import fr.wseduc.mongodb.MongoDb;
import io.vertx.core.Handler;
import io.vertx.core.Vertx;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.unit.Async;
import io.vertx.ext.unit.TestContext;
import io.vertx.ext.unit.junit.VertxUnitRunner;
import org.entcore.common.user.RepositoryEvents;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

@RunWith(VertxUnitRunner.class)
public class H5PReferencesRepositoryEventsTest {
	private static final String MONGO_ADDRESS = "test.wiki.h5p.repository.mongo";
	private static final String ID_1 = "0b6f9a4e-1c1d-4d8e-9a55-3f2b8c7d6e01";

	private Vertx vertx;
	private RepositoryEvents delegate;
	private RecordingH5PReferences references;
	private H5PReferencesRepositoryEvents events;
	private JsonObject findQuery;
	private final List<JsonObject> updates = new java.util.concurrent.CopyOnWriteArrayList<>();

	@Before
	public void setUp() {
		vertx = Vertx.vertx();
		updates.clear();
		vertx.eventBus().<JsonObject>consumer(MONGO_ADDRESS, message -> {
			if ("update".equals(message.body().getString("action"))) {
				updates.add(message.body());
				message.reply(new JsonObject().put("status", "ok").put("number", 1));
				return;
			}
			findQuery = message.body();
			message.reply(new JsonObject().put("status", "ok").put("results", new JsonArray()
					.add(new JsonObject().put("_id", "importedWiki").put("pages", new JsonArray()
							.add(new JsonObject().put("_id", "page1").put("jsonContent", new JsonObject()
									.put("type", "doc").put("content", new JsonArray().add(new JsonObject()
											.put("type", "h5p").put("attrs", new JsonObject().put("contentId", ID_1))))))
							.add(new JsonObject().put("_id", "page2").put("content", "<p>no activity</p>"))))));
		});
		MongoDb.getInstance().init(vertx.eventBus(), MONGO_ADDRESS);
		delegate = mock(RepositoryEvents.class);
		references = new RecordingH5PReferences();
		events = new H5PReferencesRepositoryEvents(delegate, references, "wiki", MongoDb.getInstance());
	}

	@After
	public void tearDown(final TestContext context) {
		vertx.close().onComplete(context.asyncAssertSuccess());
	}

	@Test
	public void importedWikisSendTheActivitiesOfTheirPages(final TestContext context) {
		final JsonObject report = new JsonObject()
				.put("resourcesNumber", "1")
				.put("resourcesIdsMap", new JsonObject()
						.put("wiki", new JsonObject().put("importedWiki", "importedWiki"))
						.put("wikiRevisions", new JsonObject().put("rev", "rev2")));
		doAnswer(invocation -> {
			final Handler<JsonObject> handler = invocation.getArgument(8);
			handler.handle(report);
			return null;
		}).when(delegate).importResources(anyString(), anyString(), anyString(), anyString(), anyString(),
				anyString(), anyString(), anyBoolean(), any());

		final Async async = context.async();
		events.importResources("import", "user", "login", "User", "/path", "fr", "host", false, result -> {
			context.assertEquals(report, result);
			vertx.setPeriodic(10, id -> {
				if (!references.calls.isEmpty()) {
					vertx.cancelTimer(id);
					context.assertEquals(Collections.singletonList("sync importedWiki page1 [" + ID_1 + "]"), references.calls);
					context.assertTrue(findQuery.encode().contains("importedWiki"));
					async.complete();
				}
			});
		});
	}

	@Test
	public void wikiImportedUnderANewIdLosesTheBlocksOfItsSource(final TestContext context) {
		final JsonObject report = new JsonObject().put("resourcesIdsMap", new JsonObject()
				.put("wiki", new JsonObject().put("archivedWiki", "importedWiki")));
		doAnswer(invocation -> {
			final Handler<JsonObject> handler = invocation.getArgument(8);
			handler.handle(report);
			return null;
		}).when(delegate).importResources(anyString(), anyString(), anyString(), anyString(), anyString(),
				anyString(), anyString(), anyBoolean(), any());

		final Async async = context.async();
		events.importResources("import", "user", "login", "User", "/path", "fr", "host", true, result ->
				vertx.setPeriodic(10, id -> {
					if (!updates.isEmpty()) {
						vertx.cancelTimer(id);
						context.assertEquals(1, updates.size());
						final JsonObject set = updates.get(0).getJsonObject("objNew").getJsonObject("$set");
						context.assertEquals("importedWiki", updates.get(0).getJsonObject("criteria").getString("_id"));
						context.assertEquals("page1", updates.get(0).getJsonObject("criteria").getString("pages._id"));
						context.assertFalse(set.getJsonObject("pages.$.jsonContent").encode().contains(ID_1));
						context.assertFalse(set.containsKey("pages.$.content"));
						// nothing is sent to the H5P service: it would refuse to attach the activity
						context.assertEquals(Collections.emptyList(), references.calls);
						async.complete();
					}
				}));
	}

	@Test
	public void duplicatedIdsAreTheOnesWhoseIdChanged() {
		final JsonObject report = new JsonObject().put("resourcesIdsMap", new JsonObject()
				.put("wiki", new JsonObject().put("a", "a").put("b", "b-duplicate")));
		org.junit.Assert.assertEquals(Collections.singletonList("b-duplicate"),
				H5PReferencesRepositoryEvents.duplicatedIds(report, "wiki"));
		org.junit.Assert.assertEquals(Collections.emptyList(), H5PReferencesRepositoryEvents.duplicatedIds(null, "wiki"));
	}

	@Test
	public void importedIdsAreTheNewIdsOfTheWikiCollection() {
		final JsonObject report = new JsonObject().put("resourcesIdsMap", new JsonObject()
				.put("wiki", new JsonObject().put("a", "a").put("b", "b-duplicate"))
				.put("wikiRevisions", new JsonObject().put("r", "r")));
		final List<String> ids = H5PReferencesRepositoryEvents.importedIds(report, "wiki");
		ids.sort(String::compareTo);
		org.junit.Assert.assertEquals(Arrays.asList("a", "b-duplicate"), ids);
		org.junit.Assert.assertEquals(Collections.emptyList(),
				H5PReferencesRepositoryEvents.importedIds(new JsonObject().put("resourcesIdsMap", new JsonObject()), "wiki"));
		org.junit.Assert.assertEquals(Collections.emptyList(), H5PReferencesRepositoryEvents.importedIds(null, "wiki"));
	}

	@Test
	public void wikisDeletedWithTheirLastManagerDeleteTheirReferences(final TestContext context) {
		final List<RepositoryEvents.ResourceChanges> changes = Arrays.asList(
				new RepositoryEvents.ResourceChanges("deletedWiki", true),
				new RepositoryEvents.ResourceChanges("updatedWiki", false));
		doAnswer(invocation -> {
			final Handler<List<RepositoryEvents.ResourceChanges>> handler = invocation.getArgument(1);
			handler.handle(changes);
			return null;
		}).when(delegate).deleteUsers(any(JsonArray.class), any());

		final java.util.concurrent.atomic.AtomicReference<List<RepositoryEvents.ResourceChanges>> received =
				new java.util.concurrent.atomic.AtomicReference<>();
		events.deleteUsers(new JsonArray().add("user"), received::set);

		// the original handler first (as ResourceBrokerRepositoryEvents), then the deletion
		context.assertEquals(changes, received.get());
		context.assertEquals(Collections.singletonList("delete deletedWiki"), references.calls);
	}
}
