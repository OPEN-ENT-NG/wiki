package net.atos.entng.wiki.service;

import fr.wseduc.mongodb.MongoDb;
import io.vertx.core.Future;
import io.vertx.core.Promise;
import io.vertx.core.Vertx;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.unit.TestContext;
import io.vertx.ext.unit.junit.VertxUnitRunner;
import net.atos.entng.wiki.exercices.ExercicesNats;
import net.atos.entng.wiki.exercices.ExercicesPageCopier;
import net.atos.entng.wiki.exercices.ExercicesTimeoutException;
import net.atos.entng.wiki.explorer.WikiExplorerPlugin;
import org.entcore.common.user.UserInfos;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.mockito.Mockito.mock;

/** Duplication of a page holding exercises, against a fake persistor and a fake Exercices service. */
@RunWith(VertxUnitRunner.class)
public class WikiServiceMongoImplDuplicatePageTest {
	private static final String MONGO_ADDRESS = "test.wiki.duplicate.mongo";
	private static final String SOURCE_WIKI = "source-wiki";
	private static final String TARGET_WIKI = "target-wiki";
	private static final String TARGET_WIKI_2 = "target-wiki-2";
	private static final String ID_1 = "0b6f9a4e-1c1d-4d8e-9a55-3f2b8c7d6e01";
	private static final String ID_2 = "7d1e2f30-aaaa-4bbb-8ccc-0123456789ab";
	private static final String ID_3 = "11111111-2222-4333-8444-555555555555";

	private Vertx vertx;
	/** Wikis returned by the fake persistor, by id. */
	private final Map<String, JsonObject> wikis = new HashMap<>();
	/** Updates received by the fake persistor. */
	private final List<JsonObject> updates = new ArrayList<>();
	/** Copy requests received by the fake Exercices service. */
	private final List<JsonObject> copies = new ArrayList<>();
	private UserInfos user;

	@Before
	public void setUp() {
		vertx = Vertx.vertx();
		vertx.eventBus().<JsonObject>consumer(MONGO_ADDRESS, message -> {
			final JsonObject body = message.body();
			if ("findone".equals(body.getString("action"))) {
				final String matcher = body.getJsonObject("matcher").encode();
				JsonObject found = null;
				for (final Map.Entry<String, JsonObject> wiki : wikis.entrySet()) {
					if (matcher.contains("\"" + wiki.getKey() + "\"")) {
						found = wiki.getValue().copy();
					}
				}
				message.reply(new JsonObject().put("status", "ok").put("result", found));
			} else {
				updates.add(body);
				message.reply(new JsonObject().put("status", "ok").put("number", 1));
			}
		});
		MongoDb.getInstance().init(vertx.eventBus(), MONGO_ADDRESS);
		user = new UserInfos();
		user.setUserId("teacher");
		user.setUsername("Teacher");
		user.setGroupsIds(Collections.singletonList("teachers"));
		wikis.put(SOURCE_WIKI, new JsonObject().put("_id", SOURCE_WIKI)
				.put("owner", new JsonObject().put("userId", "teacher"))
				.put("pages", new JsonArray()
						.add(page("p1", ID_1).put("position", 0))
						.add(page("p2", ID_2, ID_1).put("parentId", "p1").put("position", 1))
						.add(page("p3", ID_3).put("position", 2))));
		wikis.put(TARGET_WIKI, new JsonObject().put("_id", TARGET_WIKI)
				.put("owner", new JsonObject().put("userId", "teacher"))
				.put("pages", new JsonArray().add(new JsonObject().put("position", 4))));
		wikis.put(TARGET_WIKI_2, new JsonObject().put("_id", TARGET_WIKI_2)
				.put("owner", new JsonObject().put("userId", "teacher"))
				.put("pages", new JsonArray()));
	}

	@After
	public void tearDown(final TestContext context) {
		vertx.close().onComplete(context.asyncAssertSuccess());
	}

	private WikiServiceMongoImpl service(final ExercicesPageCopier copier) {
		return new WikiServiceMongoImpl(vertx, "pf", "wiki", mock(WikiExplorerPlugin.class), null, null, null, null, null,
				copier);
	}

	/** Copies each exercise to a new id made of the old one and the target wiki, after a while. */
	private ExercicesNats exercices(final AtomicInteger inFlight, final AtomicInteger maxInFlight) {
		return (subject, message, timeout) -> {
			copies.add(message.copy().put("subject", subject));
			maxInFlight.set(Math.max(maxInFlight.get(), inFlight.incrementAndGet()));
			final Promise<JsonObject> reply = Promise.promise();
			vertx.setTimer(5, id -> {
				inFlight.decrementAndGet();
				reply.complete(new JsonObject().put("status", "ok")
						.put("activityId", newId(message.getString("activityId"), message.getString("resourceId"))));
			});
			return reply.future();
		};
	}

	/** Copies each exercise at once, except for a wiki the user cannot contribute to. */
	private ExercicesNats forbiddenFor(final String forbiddenWikiId) {
		return (subject, message, timeout) -> {
			copies.add(message.copy());
			final String wikiId = message.getString("resourceId");
			return Future.succeededFuture(forbiddenWikiId.equals(wikiId)
					? new JsonObject().put("status", "rejected").put("reason", "copy.forbidden")
					: new JsonObject().put("status", "ok").put("activityId", newId(message.getString("activityId"), wikiId)));
		};
	}

	private static String newId(final String activityId, final String wikiId) {
		final String prefix = TARGET_WIKI.equals(wikiId) ? "aaaaaaaa" : "bbbbbbbb";
		return prefix + activityId.substring(8);
	}

	private static String block(final String id) {
		return "<div data-type=\"h5p\" data-activity-id=\"" + id + "\"><a href=\"/exercices/embed/" + id
				+ "\">Activité interactive</a></div>";
	}

	private static JsonObject page(final String id, final String... activityIds) {
		final StringBuilder html = new StringBuilder("<p>page</p>");
		final JsonArray content = new JsonArray();
		for (final String activityId : activityIds) {
			html.append(block(activityId));
			content.add(new JsonObject().put("type", "h5p").put("attrs", new JsonObject().put("activityId", activityId)));
		}
		return new JsonObject().put("_id", id).put("title", id).put("isVisible", true).put("content", html.toString())
				.put("jsonContent", new JsonObject().put("type", "doc").put("content", content));
	}

	/** Pages pushed to a wiki by the updates. */
	private JsonArray pushed(final String wikiId) {
		for (final JsonObject update : updates) {
			if (update.getJsonObject("criteria").encode().contains("\"" + wikiId + "\"")) {
				return update.getJsonObject("objNew").getJsonObject("$push").getJsonObject("pages").getJsonArray("$each");
			}
		}
		return null;
	}

	@Test
	public void copiedPageAndSubpageGetNewExercisesHostedByTheTargetWiki(final TestContext context) {
		final AtomicInteger maxInFlight = new AtomicInteger();
		final WikiServiceMongoImpl service = service(new ExercicesPageCopier(exercices(new AtomicInteger(), maxInFlight),
				1000L, 200));
		service.duplicatePage(user, SOURCE_WIKI, "p1", Arrays.asList(TARGET_WIKI, TARGET_WIKI_2), true)
				.onComplete(context.asyncAssertSuccess(pageIds -> {
					// each distinct exercise of the page and its subpage, for each target, one at a time
					context.assertEquals(4, copies.size());
					context.assertEquals(1, maxInFlight.get());
					final List<String> asked = new ArrayList<>();
					for (final JsonObject copy : copies) {
						context.assertEquals(ExercicesPageCopier.COPY_SUBJECT, copy.getString("subject"));
						context.assertEquals("teacher", copy.getString("userId"));
						context.assertEquals(new JsonArray().add("teachers"), copy.getJsonArray("groupIds"));
						context.assertEquals("wiki", copy.getString("application"));
						// an exercise attached to the source wiki is copied as that wiki shows it
						context.assertEquals(SOURCE_WIKI, copy.getString("sourceResourceId"));
						asked.add(copy.getString("activityId") + "@" + copy.getString("resourceId"));
					}
					context.assertEquals(Arrays.asList(ID_1 + "@" + TARGET_WIKI, ID_2 + "@" + TARGET_WIKI,
							ID_1 + "@" + TARGET_WIKI_2, ID_2 + "@" + TARGET_WIKI_2), asked);

					for (final String wikiId : Arrays.asList(TARGET_WIKI, TARGET_WIKI_2)) {
						final JsonArray pages = pushed(wikiId);
						context.assertEquals(2, pages.size());
						final JsonObject newPage = pages.getJsonObject(0);
						final JsonObject newSubPage = pages.getJsonObject(1);
						final JsonObject expectedPage = page("p1", newId(ID_1, wikiId));
						final JsonObject expectedSubPage = page("p2", newId(ID_2, wikiId), newId(ID_1, wikiId));
						context.assertEquals(expectedPage.getString("content"), newPage.getString("content"));
						context.assertEquals(expectedPage.getJsonObject("jsonContent"), newPage.getJsonObject("jsonContent"));
						context.assertEquals(expectedSubPage.getString("content"), newSubPage.getString("content"));
						context.assertEquals(expectedSubPage.getJsonObject("jsonContent"),
								newSubPage.getJsonObject("jsonContent"));
						context.assertEquals(newPage.getString("_id"), newSubPage.getString("parentId"));
						context.assertFalse(pages.encode().contains(ID_1));
						context.assertFalse(pages.encode().contains(ID_2));
					}
					context.assertEquals(5, pushed(TARGET_WIKI).getJsonObject(0).getInteger("position"));
				}));
	}

	@Test
	public void userWhoCannotContributeToTheTargetGetsTheForbiddenKeyAndNothingIsPushed(final TestContext context) {
		final ExercicesNats forbidden = (subject, message, timeout) -> {
			copies.add(message);
			return Future.succeededFuture(new JsonObject().put("status", "rejected").put("reason", "copy.forbidden"));
		};
		service(new ExercicesPageCopier(forbidden, 1000L, 200))
				.duplicatePage(user, SOURCE_WIKI, "p1", Collections.singletonList(TARGET_WIKI), true)
				.onComplete(context.asyncAssertFailure(e -> {
					context.assertEquals(ExercicesPageCopier.ERROR_FORBIDDEN, e.getMessage());
					context.assertEquals(1, copies.size());
					context.assertTrue(updates.isEmpty());
				}));
	}

	@Test
	public void silentServiceGetsTheUnavailableKeyAndNothingIsPushed(final TestContext context) {
		final ExercicesNats silent = (subject, message, timeout) -> Future.failedFuture(
				new ExercicesTimeoutException("no reply in time", null));
		service(new ExercicesPageCopier(silent, 1000L, 200))
				.duplicatePage(user, SOURCE_WIKI, "p1", Collections.singletonList(TARGET_WIKI), false)
				.onComplete(context.asyncAssertFailure(e -> {
					context.assertEquals(ExercicesPageCopier.ERROR_UNAVAILABLE, e.getMessage());
					context.assertTrue(updates.isEmpty());
				}));
	}

	@Test
	public void tooManyExercisesGetTheTooManyKeyWithoutRequest(final TestContext context) {
		service(new ExercicesPageCopier(exercices(new AtomicInteger(), new AtomicInteger()), 1000L, 1))
				.duplicatePage(user, SOURCE_WIKI, "p1", Collections.singletonList(TARGET_WIKI), true)
				.onComplete(context.asyncAssertFailure(e -> {
					context.assertEquals(ExercicesPageCopier.ERROR_TOO_MANY, e.getMessage());
					context.assertTrue(copies.isEmpty());
					context.assertTrue(updates.isEmpty());
				}));
	}

	@Test
	public void pagesWithoutExerciseAreDuplicatedWithoutRequest(final TestContext context) {
		wikis.get(SOURCE_WIKI).getJsonArray("pages").getJsonObject(0).put("content", "<p>page</p>")
				.put("jsonContent", new JsonObject().put("type", "doc"));
		service(new ExercicesPageCopier(exercices(new AtomicInteger(), new AtomicInteger()), 1000L, 200))
				.duplicatePage(user, SOURCE_WIKI, "p1", Collections.singletonList(TARGET_WIKI), false)
				.onComplete(context.asyncAssertSuccess(pageIds -> {
					context.assertTrue(copies.isEmpty());
					context.assertEquals("<p>page</p>", pushed(TARGET_WIKI).getJsonObject(0).getString("content"));
				}));
	}

	@Test
	public void failedTargetFollowedByAnotherAddsThePageNowhere(final TestContext context) {
		service(new ExercicesPageCopier(forbiddenFor(TARGET_WIKI), 1000L, 200))
				.duplicatePage(user, SOURCE_WIKI, "p1", Arrays.asList(TARGET_WIKI, TARGET_WIKI_2), true)
				.onComplete(context.asyncAssertFailure(e -> {
					context.assertEquals(ExercicesPageCopier.ERROR_FORBIDDEN, e.getMessage());
					// the first copy fails: the next ones are not asked for
					context.assertEquals(1, copies.size());
					context.assertTrue(updates.isEmpty());
				}));
	}

	@Test
	public void targetFailedAfterAnotherAddsThePageNowhere(final TestContext context) {
		service(new ExercicesPageCopier(forbiddenFor(TARGET_WIKI), 1000L, 200))
				.duplicatePage(user, SOURCE_WIKI, "p1", Arrays.asList(TARGET_WIKI_2, TARGET_WIKI), true)
				.onComplete(context.asyncAssertFailure(e -> {
					context.assertEquals(ExercicesPageCopier.ERROR_FORBIDDEN, e.getMessage());
					// the copies for the first wiki stay without any page
					context.assertEquals(3, copies.size());
					context.assertTrue(updates.isEmpty());
				}));
	}

	@Test
	public void wikiListedTwiceGetsThePageAndItsExercisesOnce(final TestContext context) {
		service(new ExercicesPageCopier(exercices(new AtomicInteger(), new AtomicInteger()), 1000L, 2))
				.duplicatePage(user, SOURCE_WIKI, "p1", Arrays.asList(TARGET_WIKI, TARGET_WIKI, TARGET_WIKI), true)
				.onComplete(context.asyncAssertSuccess(pageIds -> {
					context.assertEquals(1, pageIds.size());
					context.assertEquals(TARGET_WIKI, pageIds.get(0).getWikiId());
					context.assertEquals(2, copies.size());
					context.assertEquals(1, updates.size());
					context.assertEquals(2, pushed(TARGET_WIKI).size());
				}));
	}

	@Test
	public void theLimitCountsTheCopiesForAllTheTargetWikis(final TestContext context) {
		// 3 distinct exercises for 2 wikis: 6 copies
		wikis.get(SOURCE_WIKI).getJsonArray("pages").set(0, page("p1", ID_1, ID_3).put("position", 0));
		service(new ExercicesPageCopier(exercices(new AtomicInteger(), new AtomicInteger()), 1000L, 5))
				.duplicatePage(user, SOURCE_WIKI, "p1", Arrays.asList(TARGET_WIKI, TARGET_WIKI_2), true)
				.onComplete(context.asyncAssertFailure(e -> {
					context.assertEquals(ExercicesPageCopier.ERROR_TOO_MANY, e.getMessage());
					context.assertTrue(copies.isEmpty());
					context.assertTrue(updates.isEmpty());
				}));
	}

	@Test
	public void wikiListedTwiceGetsThePageOnceWithoutExercise(final TestContext context) {
		service(null)
				.duplicatePage(user, SOURCE_WIKI, "p1", Arrays.asList(TARGET_WIKI, TARGET_WIKI), false)
				.onComplete(context.asyncAssertSuccess(pageIds -> {
					context.assertEquals(1, pageIds.size());
					context.assertEquals(1, updates.size());
				}));
	}

	@Test
	public void withoutTheExercicesIntegrationThePagesKeepTheirIds(final TestContext context) {
		service(null)
				.duplicatePage(user, SOURCE_WIKI, "p1", Collections.singletonList(TARGET_WIKI), true)
				.onComplete(context.asyncAssertSuccess(pageIds -> {
					final JsonArray pages = pushed(TARGET_WIKI);
					context.assertEquals(page("p1", ID_1).getString("content"), pages.getJsonObject(0).getString("content"));
					context.assertEquals(page("p2", ID_2, ID_1).getJsonObject("jsonContent"),
							pages.getJsonObject(1).getJsonObject("jsonContent"));
				}));
	}
}
