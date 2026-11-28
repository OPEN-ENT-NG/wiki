package net.atos.entng.wiki.service;

import fr.wseduc.mongodb.MongoDb;
import fr.wseduc.transformer.IContentTransformerClient;
import fr.wseduc.transformer.to.ContentTransformerRequest;
import fr.wseduc.transformer.to.ContentTransformerResponse;
import fr.wseduc.webutils.Either;
import io.vertx.core.Future;
import io.vertx.core.Handler;
import io.vertx.core.Vertx;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.unit.Async;
import io.vertx.ext.unit.TestContext;
import io.vertx.ext.unit.junit.VertxUnitRunner;
import net.atos.entng.wiki.explorer.WikiExplorerPlugin;
import net.atos.entng.wiki.h5p.RecordingH5PReferences;
import org.entcore.common.audience.AudienceHelper;
import org.entcore.common.editor.IContentTransformerEventRecorder;
import org.entcore.common.explorer.IdAndVersion;
import org.entcore.common.user.UserInfos;
import org.entcore.edificewikigenerator.CourseHierarchy;
import org.entcore.edificewikigenerator.PageStructure;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * When the wiki tells the H5P service where its activities are used: after each stored
 * write of a page (C, h5p.references.sync) and after each deletion (D, h5p.references.delete),
 * never when the write failed, and without blocking the page when the H5P service fails.
 */
@RunWith(VertxUnitRunner.class)
public class WikiServiceMongoImplH5PTest {
	private static final String MONGO_ADDRESS = "test.wiki.h5p.mongo";
	private static final String ID_1 = "0b6f9a4e-1c1d-4d8e-9a55-3f2b8c7d6e01";
	private static final String ID_2 = "7d1e2f30-aaaa-4bbb-8ccc-0123456789ab";

	private Vertx vertx;
	private RecordingH5PReferences references;
	private IContentTransformerClient transformer;
	private WikiServiceMongoImpl service;
	/** Wikis served by the fake persistor, by id. */
	private final Map<String, JsonObject> wikis = new HashMap<>();
	/** Status of the next updates ("ok" or "error"). */
	private String updateStatus;
	private UserInfos owner;
	/** Last update of the fake persistor. */
	private JsonObject lastUpdate;

	@Before
	public void setUp() {
		vertx = Vertx.vertx();
		updateStatus = "ok";
		wikis.clear();
		startFakeMongo();
		MongoDb.getInstance().init(vertx.eventBus(), MONGO_ADDRESS);

		owner = new UserInfos();
		owner.setUserId("owner");
		owner.setUsername("Owner");
		owner.setGroupsIds(new ArrayList<>());

		wikis.put("wiki", new JsonObject()
				.put("_id", "wiki")
				.put("owner", new JsonObject().put("userId", "owner").put("displayName", "Owner"))
				.put("shared", new JsonArray())
				.put("pages", new JsonArray()
						.add(page("withActivity", ID_1))
						.add(page("withoutActivity"))));
		wikis.put("target", new JsonObject()
				.put("_id", "target")
				.put("owner", new JsonObject().put("userId", "owner"))
				.put("shared", new JsonArray())
				.put("pages", new JsonArray()));

		final WikiExplorerPlugin plugin = mock(WikiExplorerPlugin.class);
		when(plugin.getSecuredActions()).thenReturn(new HashMap<>());
		when(plugin.getCreatorForModel(any())).thenReturn(Optional.empty());
		when(plugin.notifyUpsert(any(UserInfos.class), any(JsonObject.class))).thenReturn(Future.succeededFuture());
		when(plugin.notifyDeleteById(any(UserInfos.class), any(IdAndVersion.class))).thenReturn(Future.succeededFuture());
		final AudienceHelper audienceHelper = mock(AudienceHelper.class);
		when(audienceHelper.notifyResourcesDeletion(anyString(), anyString(), any())).thenReturn(Future.succeededFuture());
		transformer = mock(IContentTransformerClient.class);
		transformWith(request -> Future.succeededFuture(transformed(ID_2, ID_1)));

		references = new RecordingH5PReferences();
		service = new WikiServiceMongoImpl(vertx, "test", "wiki", plugin, transformer,
				mock(IContentTransformerEventRecorder.class), audienceHelper, null, null, references);
	}

	@After
	public void tearDown(final TestContext context) {
		vertx.close().onComplete(context.asyncAssertSuccess());
	}

	@Test
	public void createdPageSendsItsTransformedActivities(final TestContext context) {
		service.createPage(owner, "wiki", newPage("<p>raw editor HTML</p>"), null, onRight(context, result ->
				context.assertEquals(Collections.singletonList("sync wiki newPage [" + ID_2 + ", " + ID_1 + "]"),
						references.calls)));
	}

	@Test
	public void createdPageWithoutActivitySendsNothing(final TestContext context) {
		transformWith(request -> Future.succeededFuture(transformed()));
		service.createPage(owner, "wiki", newPage("<p>text</p>"), null, onRight(context, result ->
				context.assertEquals(Collections.emptyList(), references.calls)));
	}

	@Test
	public void createdPageKeepsItsHtmlActivitiesWhenTheTransformerFails(final TestContext context) {
		transformWith(request -> Future.failedFuture("transformer down"));
		final String html = "<div class=\"h5p-activity\" data-h5p-id=\"" + ID_1 + "\"></div>";
		service.createPage(owner, "wiki", newPage(html), null, onRight(context, result ->
				context.assertEquals(Collections.singletonList("sync wiki newPage [" + ID_1 + "]"), references.calls)));
	}

	@Test
	public void failedWriteSendsNothing(final TestContext context) {
		updateStatus = "error";
		final Async async = context.async();
		service.createPage(owner, "wiki", newPage("<p>x</p>"), null, result -> {
			context.assertTrue(result.isLeft());
			context.assertEquals(Collections.emptyList(), references.calls);
			async.complete();
		});
	}

	@Test
	public void unavailableH5PServiceDoesNotBlockThePage(final TestContext context) {
		references.failure = "throw";
		service.createPage(owner, "wiki", newPage("<p>x</p>"), null, onRight(context, result ->
				context.assertEquals(1, references.calls.size())));
	}

	@Test
	public void updatedPageSendsItsActivitiesAfterTheWrite(final TestContext context) {
		final JsonObject payload = new JsonObject().put("title", "Edited").put("content", "<p>edited</p>").put("isVisible", true);
		service.updatePage(owner, "wiki", "withoutActivity", payload, null, onRight(context, result ->
				context.assertEquals(Collections.singletonList("sync wiki withoutActivity [" + ID_2 + ", " + ID_1 + "]"),
						references.calls)));
	}

	@Test
	public void pageThatLosesItsActivitiesSendsAnEmptyList(final TestContext context) {
		transformWith(request -> Future.succeededFuture(transformed()));
		// Same request as restoring a revision without the activity
		final JsonObject payload = new JsonObject().put("title", "Restored").put("content", "<p>old</p>").put("isVisible", true);
		service.updatePage(owner, "wiki", "withActivity", payload, null, onRight(context, result ->
				context.assertEquals(Collections.singletonList("sync wiki withActivity []"), references.calls)));
	}

	@Test
	public void updateWithoutContentSendsNothing(final TestContext context) {
		// visibility or title change only: the content is not rewritten
		final JsonObject payload = new JsonObject().put("title", "Renamed").put("isVisible", true);
		service.updatePage(owner, "wiki", "withActivity", payload, null, onRight(context, result ->
				context.assertEquals(Collections.emptyList(), references.calls)));
	}

	@Test
	public void updateWhileTheTransformerFailsKeepsTheStoredActivities(final TestContext context) {
		// the content is not replaced when the transformer fails: nothing changed for H5P
		transformWith(request -> Future.failedFuture("transformer down"));
		final JsonObject payload = new JsonObject().put("title", "Edited").put("content", "<p>edited</p>").put("isVisible", true);
		service.updatePage(owner, "wiki", "withActivity", payload, null, onRight(context, result ->
				context.assertEquals(Collections.emptyList(), references.calls)));
	}

	@Test
	public void pageDuplicatedInTheSameWikiSendsTheActivitiesOfTheCopy(final TestContext context) {
		service.duplicatePage(owner, "wiki", "withActivity", Collections.singletonList("wiki"), false)
				.onComplete(context.asyncAssertSuccess(newPages -> {
					final String copyId = newPages.get(0).getPageId();
					context.assertEquals(Collections.singletonList("sync wiki " + copyId + " [" + ID_1 + "]"),
							references.calls);
					context.assertTrue(pushedPages().encode().contains(ID_1));
				}));
	}

	@Test
	public void pageDuplicatedInAnotherWikiLosesItsBlocksAndSendsNothing(final TestContext context) {
		service.duplicatePage(owner, "wiki", "withActivity", Collections.singletonList("target"), false)
				.onComplete(context.asyncAssertSuccess(newPages -> {
					// the H5P service would refuse to attach the activity to another wiki
					context.assertEquals(Collections.emptyList(), references.calls);
					final JsonArray pushed = pushedPages();
					context.assertEquals(1, pushed.size());
					context.assertFalse(pushed.encode().contains(ID_1));
					context.assertFalse(pushed.encode().contains("h5p"));
					// the rest of the page is kept
					context.assertTrue(pushed.getJsonObject(0).getString("content").contains("withActivity"));
				}));
	}

	@Test
	public void deletedPagesDeleteTheirReferences(final TestContext context) {
		final JsonObject wiki = wikis.get("wiki").copy();
		wiki.put("rights", new JsonArray().add("creator:owner"));
		service.deletePages(owner, wiki, new HashSet<>(Arrays.asList("withActivity", "withoutActivity")))
				.onComplete(context.asyncAssertSuccess(notify -> context.assertEquals(
						new HashSet<>(Arrays.asList("delete wiki withActivity", "delete wiki withoutActivity")),
						new HashSet<>(references.calls))));
	}

	@Test
	public void failedPageDeletionSendsNothing(final TestContext context) {
		updateStatus = "error";
		final JsonObject wiki = wikis.get("wiki").copy();
		wiki.put("rights", new JsonArray().add("creator:owner"));
		service.deletePages(owner, wiki, Collections.singleton("withActivity"))
				.onComplete(context.asyncAssertFailure(e -> context.assertEquals(Collections.emptyList(), references.calls)));
	}

	@Test
	public void deletedWikiDeletesAllItsReferences(final TestContext context) {
		final Async async = context.async();
		service.deleteWiki(owner, "wiki", result -> {
			context.assertTrue(result.isRight());
			context.assertEquals(Collections.singletonList("delete wiki"), references.calls);
			async.complete();
		});
	}

	@Test
	public void aiStructureReplacesThePagesAndTheirReferences(final TestContext context) {
		final CourseHierarchy structure = new CourseHierarchy(false,
				Collections.singletonList(new PageStructure(true, null, 0, "theme", "Generated")), "wiki");
		service.updateWikiStructureFromAI("wiki", structure).onComplete(context.asyncAssertSuccess(v ->
				context.assertEquals(Collections.singletonList("delete wiki withActivity"), references.calls)));
	}

	// ---------------------------------------------------------------- helpers

	/** Pages pushed to the target wiki by the last update. */
	private JsonArray pushedPages() {
		return lastUpdate.getJsonObject("objNew").getJsonObject("$push").getJsonObject("pages").getJsonArray("$each");
	}

	private static JsonObject newPage(final String content) {
		return new JsonObject().put("_id", "newPage").put("title", "New").put("content", content).put("isVisible", true);
	}

	private Handler<Either<String, JsonObject>> onRight(final TestContext context, final Handler<JsonObject> assertions) {
		final Async async = context.async();
		return result -> {
			if (result.isLeft()) {
				context.fail(result.left().getValue());
				return;
			}
			assertions.handle(result.right().getValue());
			async.complete();
		};
	}

	private void transformWith(final Function<ContentTransformerRequest, Future<ContentTransformerResponse>> answer) {
		when(transformer.transform(any(ContentTransformerRequest.class)))
				.thenAnswer(invocation -> answer.apply(invocation.getArgument(0)));
	}

	private static ContentTransformerResponse transformed(final String... contentIds) {
		final JsonObject json = doc(contentIds);
		return new ContentTransformerResponse(1, "<p>clean</p>", json.getMap(), "", "<p>clean</p>", json.getMap());
	}

	private static JsonObject doc(final String... contentIds) {
		final JsonArray content = new JsonArray().add(new JsonObject().put("type", "paragraph"));
		for (final String contentId : contentIds) {
			content.add(new JsonObject().put("type", "h5p").put("attrs", new JsonObject().put("contentId", contentId)));
		}
		return new JsonObject().put("type", "doc").put("content", content);
	}

	private static JsonObject page(final String id, final String... contentIds) {
		return new JsonObject()
				.put("_id", id)
				.put("title", id)
				.put("author", "owner")
				.put("isVisible", true)
				.put("position", 0)
				.put("contentVersion", 1)
				.put("content", "<p>" + id + "</p>")
				.put("jsonContent", doc(contentIds));
	}

	/** Minimal mod-mongo-persistor: wikis by id, positional page projection, writes acknowledged. */
	private void startFakeMongo() {
		vertx.eventBus().<JsonObject>consumer(MONGO_ADDRESS, message -> {
			final JsonObject body = message.body();
			final String action = body.getString("action");
			switch (action) {
				case "findone": {
					final JsonObject matcher = body.getJsonObject("matcher", new JsonObject());
					final JsonObject keys = body.getJsonObject("keys");
					final JsonObject wiki = wikis.get(String.valueOf(find(matcher, "_id")));
					if (wiki == null) {
						message.reply(new JsonObject().put("status", "ok"));
					} else if (keys != null && keys.containsKey("pages.$")) {
						final Object pageId = find(matcher, "pages._id");
						final JsonArray pages = new JsonArray();
						wiki.getJsonArray("pages").stream()
								.filter(p -> pageId != null && pageId.equals(((JsonObject) p).getString("_id")))
								.forEach(p -> pages.add(((JsonObject) p).copy()));
						message.reply(new JsonObject().put("status", "ok").put("result", new JsonObject().put("pages", pages)));
					} else {
						message.reply(new JsonObject().put("status", "ok").put("result", wiki.copy()));
					}
					break;
				}
				case "update":
				case "delete":
					if ("update".equals(action)) {
						lastUpdate = body;
					}
					message.reply("ok".equals(updateStatus)
							? new JsonObject().put("status", "ok").put("number", 1)
							: new JsonObject().put("status", "error").put("message", "write failed"));
					break;
				case "find":
					message.reply(new JsonObject().put("status", "ok").put("results", new JsonArray()));
					break;
				default:
					message.reply(new JsonObject().put("status", "ok").put("number", 1).put("_id", "id"));
			}
		});
	}

	/** Value of a field anywhere in a Mongo matcher ({@code {_id: x}}, {@code {$and: [...]}}). */
	private static Object find(final Object node, final String field) {
		if (node instanceof JsonObject) {
			final JsonObject json = (JsonObject) node;
			if (json.containsKey(field)) {
				final Object value = json.getValue(field);
				return value instanceof JsonObject && ((JsonObject) value).containsKey("$eq")
						? ((JsonObject) value).getValue("$eq") : value;
			}
			for (final String key : json.fieldNames()) {
				final Object found = find(json.getValue(key), field);
				if (found != null) {
					return found;
				}
			}
		} else if (node instanceof JsonArray) {
			for (final Object child : (JsonArray) node) {
				final Object found = find(child, field);
				if (found != null) {
					return found;
				}
			}
		}
		return null;
	}
}
