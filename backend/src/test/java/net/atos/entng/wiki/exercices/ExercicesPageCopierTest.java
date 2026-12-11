package net.atos.entng.wiki.exercices;

import io.vertx.core.AsyncResult;
import io.vertx.core.Future;
import io.vertx.core.Promise;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.entcore.common.user.UserInfos;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class ExercicesPageCopierTest {
	private static final String SOURCE_WIKI = "3f1c7c2a-0d4e-4c3b-9a43-111111111111";
	private static final String TARGET_WIKI = "3f1c7c2a-0d4e-4c3b-9a43-222222222222";
	private static final String TARGET_WIKI_2 = "3f1c7c2a-0d4e-4c3b-9a43-333333333333";
	private static final String ID_1 = "0b6f9a4e-1c1d-4d8e-9a55-3f2b8c7d6e01";
	private static final String ID_2 = "7d1e2f30-aaaa-4bbb-8ccc-0123456789ab";
	private static final String ID_3 = "11111111-2222-4333-8444-555555555555";
	private static final long TIMEOUT = 1234L;

	private FakeExercicesService service;
	private ExercicesPageCopier copier;
	private UserInfos user;

	@Before
	public void setUp() {
		service = new FakeExercicesService();
		copier = new ExercicesPageCopier(service, TIMEOUT, 3);
		user = new UserInfos();
		user.setUserId("teacher");
		user.setGroupsIds(Arrays.asList("teachers", "school"));
		for (final String id : Arrays.asList(ID_1, ID_2, ID_3)) {
			service.host(id, SOURCE_WIKI, FakeExercicesService.packageOf("quiz " + id, 10));
		}
	}

	/** The fake service answers at once: the future is already complete. */
	private static <T> T result(final AsyncResult<T> future) {
		if (future.failed()) {
			throw new AssertionError("failed: " + future.cause().getMessage(), future.cause());
		}
		return future.result();
	}

	private static String failure(final AsyncResult<?> future) {
		assertTrue("should have failed", future.failed());
		return future.cause().getMessage();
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
		return new JsonObject().put("_id", id).put("content", html.toString())
				.put("jsonContent", new JsonObject().put("type", "doc").put("content", content));
	}

	private List<JsonObject> copies() {
		return service.requests(ExercicesPageCopier.COPY_SUBJECT);
	}

	private void reply(final String activityId, final JsonObject reply) {
		service.copyReplies.put(activityId, reply);
	}

	private static Map<String, JsonArray> pagesByTarget(final Object... targetAndPages) {
		final Map<String, JsonArray> pages = new LinkedHashMap<>();
		for (int i = 0; i < targetAndPages.length; i += 2) {
			pages.put((String) targetAndPages[i], (JsonArray) targetAndPages[i + 1]);
		}
		return pages;
	}

	/** Exercises hosted by a wiki, with the package of the original exercise. */
	private String copyOf(final String activityId, final String wikiId) {
		for (final Map.Entry<String, String> host : service.hosts.entrySet()) {
			if (wikiId.equals(host.getValue())
					&& service.packages.get(host.getKey()).equals(service.packages.get(activityId))) {
				return host.getKey();
			}
		}
		return null;
	}

	@Test
	public void eachExerciseBecomesANewOneHostedByTheTargetWiki() {
		final Map<String, String> newIds = result(copier.copy(user, SOURCE_WIKI,
				Arrays.asList(ID_1, ID_2.toUpperCase(), ID_1), TARGET_WIKI));

		assertEquals(Arrays.asList(ID_1, ID_2), new ArrayList<>(newIds.keySet()));
		for (final Map.Entry<String, String> entry : newIds.entrySet()) {
			assertNotEquals(entry.getKey(), entry.getValue());
			assertEquals(TARGET_WIKI, service.hosts.get(entry.getValue()));
			assertEquals(service.packages.get(entry.getKey()), service.packages.get(entry.getValue()));
		}
		// one request per distinct exercise, on behalf of the user, from the source wiki to the
		// target wiki
		assertEquals(Arrays.asList(
				new JsonObject().put("activityId", ID_1).put("userId", "teacher")
						.put("groupIds", new JsonArray().add("teachers").add("school"))
						.put("application", "wiki").put("resourceId", TARGET_WIKI)
						.put("sourceResourceId", SOURCE_WIKI),
				new JsonObject().put("activityId", ID_2).put("userId", "teacher")
						.put("groupIds", new JsonArray().add("teachers").add("school"))
						.put("application", "wiki").put("resourceId", TARGET_WIKI)
						.put("sourceResourceId", SOURCE_WIKI)), copies());
		assertEquals(TIMEOUT, (long) service.requests.get(0).getLong("timeout"));
	}

	@Test
	public void unknownSourceWikiIsNotSent() {
		result(copier.copy(user, null, Collections.singletonList(ID_1), TARGET_WIKI));
		assertFalse(copies().get(0).containsKey("sourceResourceId"));
	}

	@Test
	public void everyTargetWikiNamesTheSourceWiki() {
		result(new ExercicesPageCopier(service, TIMEOUT, 4).copyInPages(user, SOURCE_WIKI,
				pagesByTarget(TARGET_WIKI, new JsonArray().add(page("p1", ID_1)),
						TARGET_WIKI_2, new JsonArray().add(page("p1", ID_1)))));
		assertEquals(2, copies().size());
		for (final JsonObject copy : copies()) {
			assertEquals(SOURCE_WIKI, copy.getString("sourceResourceId"));
		}
	}

	@Test
	public void newIdIsLowered() {
		final String upper = "AAAAAAAA-BBBB-4CCC-8DDD-EEEEEEEEEEEE";
		reply(ID_1, new JsonObject().put("status", "ok").put("activityId", upper));
		assertEquals(Collections.singletonMap(ID_1, upper.toLowerCase()),
				result(copier.copy(user, SOURCE_WIKI, Collections.singletonList(ID_1), TARGET_WIKI)));
	}

	@Test
	public void userWithoutGroupsSendsAnEmptyList() {
		user.setGroupsIds(null);
		result(copier.copy(user, SOURCE_WIKI, Collections.singletonList(ID_1), TARGET_WIKI));
		assertEquals(new JsonArray(), copies().get(0).getJsonArray("groupIds"));
	}

	@Test
	public void exerciseNotFoundKeepsItsIdAndTheOthersAreCopied() {
		service.packages.remove(ID_1);
		final Map<String, String> newIds = result(copier.copy(user, SOURCE_WIKI, Arrays.asList(ID_1, ID_2),
				TARGET_WIKI));
		assertEquals(Collections.singleton(ID_2), newIds.keySet());
		assertEquals(2, copies().size());
	}

	@Test
	public void userWhoCannotContributeToTheTargetFailsWithForbiddenAndStops() {
		reply(ID_1, new JsonObject().put("status", "rejected").put("reason", "copy.forbidden"));
		assertEquals(ExercicesPageCopier.ERROR_FORBIDDEN,
				failure(copier.copy(user, SOURCE_WIKI, Arrays.asList(ID_1, ID_2), TARGET_WIKI)));
		assertEquals(1, copies().size());
	}

	@Test
	public void profileOfTheSessionIsSent() {
		user.setType("Student");
		result(copier.copy(user, SOURCE_WIKI, Collections.singletonList(ID_1), TARGET_WIKI));
		assertEquals("Student", copies().get(0).getString("profile"));
	}

	@Test
	public void sessionWithoutProfileSendsNone() {
		for (final String type : Arrays.asList(null, "", "  ")) {
			setUp();
			user.setType(type);
			result(copier.copy(user, SOURCE_WIKI, Collections.singletonList(ID_1), TARGET_WIKI));
			assertFalse(String.valueOf(type), copies().get(0).containsKey("profile"));
		}
	}

	@Test
	public void userWhoOnlyReadsTheSourceFailsWithSourceForbiddenAndStops() {
		user.setType("Student");
		reply(ID_1, new JsonObject().put("status", "rejected").put("reason", "activity.copy_forbidden"));
		assertEquals(ExercicesPageCopier.ERROR_SOURCE_FORBIDDEN,
				failure(copier.copy(user, SOURCE_WIKI, Arrays.asList(ID_1, ID_2), TARGET_WIKI)));
		assertEquals(1, copies().size());
	}

	@Test
	public void sourceForbiddenForALaterExerciseLeavesEveryPageUnchanged() {
		user.setType("Relative");
		reply(ID_2, new JsonObject().put("status", "rejected").put("reason", "activity.copy_forbidden"));
		final JsonArray pages = new JsonArray().add(page("p1", ID_1)).add(page("p2", ID_2));
		final JsonArray before = pages.copy();
		assertEquals(ExercicesPageCopier.ERROR_SOURCE_FORBIDDEN,
				failure(copier.copyInPages(user, SOURCE_WIKI, pagesByTarget(TARGET_WIKI, pages))));
		assertEquals(before, pages);
	}

	@Test
	public void anyOtherReplyFailsWithUnavailableAndStops() {
		final List<JsonObject> replies = Arrays.asList(
				new JsonObject().put("status", "rejected").put("reason", "copy.request_invalid"),
				new JsonObject().put("status", "rejected").put("reason", "host.unavailable"),
				new JsonObject().put("status", "rejected"),
				new JsonObject().put("status", "error"),
				new JsonObject().put("status", "copied").put("activityId", ID_3),
				new JsonObject().put("status", "ok"),
				new JsonObject().put("status", "ok").put("activityId", "not-an-id"),
				new JsonObject().put("status", 1).put("reason", "copy.forbidden"),
				new JsonObject());
		for (final JsonObject reply : replies) {
			setUp();
			reply(ID_2, reply);
			assertEquals(reply.encode(), ExercicesPageCopier.ERROR_UNAVAILABLE,
					failure(copier.copy(user, SOURCE_WIKI, Arrays.asList(ID_1, ID_2, ID_3), TARGET_WIKI)));
			assertEquals(reply.encode(), 2, copies().size());
		}
	}

	@Test
	public void serviceWithoutReplyFailsWithUnavailableAndStops() {
		final List<RuntimeException> failures = Arrays.asList(
				new ExercicesUnavailableException("no responders", null),
				new ExercicesTimeoutException("no reply in time", null),
				new IllegalStateException("exercices.activity.copy: internal"));
		for (final RuntimeException e : failures) {
			final List<String> asked = new ArrayList<>();
			final ExercicesPageCopier failing = new ExercicesPageCopier((subject, message, timeout) -> {
				asked.add(message.getString("activityId"));
				return Future.failedFuture(e);
			}, TIMEOUT, 3);
			assertEquals(ExercicesPageCopier.ERROR_UNAVAILABLE,
					failure(failing.copy(user, SOURCE_WIKI, Arrays.asList(ID_1, ID_2), TARGET_WIKI)));
			assertEquals(Collections.singletonList(ID_1), asked);
		}
	}

	@Test
	public void exercisesAreCopiedOneAfterTheOther() {
		final List<Promise<JsonObject>> pending = new ArrayList<>();
		final ExercicesPageCopier slow = new ExercicesPageCopier((subject, message, timeout) -> {
			final Promise<JsonObject> reply = Promise.promise();
			pending.add(reply);
			return reply.future();
		}, TIMEOUT, 3);

		final Future<Map<String, String>> copied = slow.copy(user, SOURCE_WIKI, Arrays.asList(ID_1, ID_2),
				TARGET_WIKI);
		assertEquals(1, pending.size());
		pending.get(0).complete(new JsonObject().put("status", "ok").put("activityId", ID_3));
		assertEquals(2, pending.size());
		assertFalse(copied.isComplete());
		pending.get(1).complete(new JsonObject().put("status", "not-found"));
		assertEquals(Collections.singletonMap(ID_1, ID_3), result(copied));
	}

	@Test
	public void tooManyExercisesFailWithoutAnyRequest() {
		final String id4 = "22222222-3333-4444-8555-666666666666";
		service.host(id4, SOURCE_WIKI, FakeExercicesService.packageOf("quiz 4", 10));
		assertEquals(ExercicesPageCopier.ERROR_TOO_MANY,
				failure(copier.copy(user, SOURCE_WIKI, Arrays.asList(ID_1, ID_2, ID_3, id4), TARGET_WIKI)));
		assertTrue(service.requests.isEmpty());
		// the limit counts distinct exercises
		assertEquals(3, result(copier.copy(user, SOURCE_WIKI, Arrays.asList(ID_1, ID_2, ID_3, ID_1.toUpperCase()),
				TARGET_WIKI)).size());
	}

	@Test
	public void noExerciseNoRequest() {
		assertTrue(result(copier.copy(user, SOURCE_WIKI, Collections.emptyList(), TARGET_WIKI)).isEmpty());
		assertTrue(result(copier.copy(user, SOURCE_WIKI, null, TARGET_WIKI)).isEmpty());
		assertTrue(result(copier.copy(user, SOURCE_WIKI, Collections.singletonList("not-an-id"), TARGET_WIKI))
				.isEmpty());
		result(copier.copyInPages(user, SOURCE_WIKI,
				pagesByTarget(TARGET_WIKI, new JsonArray().add(page("p1")).add(page("p2")),
						TARGET_WIKI_2, new JsonArray().add(page("p1")))));
		assertTrue(service.requests.isEmpty());
	}

	@Test
	public void idsAreReplacedInTheHtmlAndTheJsonOfEveryPage() {
		service.packages.remove(ID_3);
		final JsonArray pages = new JsonArray()
				.add(page("p1", ID_1, ID_3))
				.add(page("p2"))
				.add(page("p3", ID_2, ID_1));

		result(copier.copyInPages(user, SOURCE_WIKI, pagesByTarget(TARGET_WIKI, pages)));

		assertEquals(3, copies().size());
		final String new1 = copyOf(ID_1, TARGET_WIKI);
		final String new2 = copyOf(ID_2, TARGET_WIKI);
		assertNotNull(new1);
		assertNotNull(new2);
		// the exercise not found keeps its id
		assertEquals(page("p1", new1, ID_3), pages.getJsonObject(0));
		assertEquals(page("p2"), pages.getJsonObject(1));
		assertEquals(page("p3", new2, new1), pages.getJsonObject(2));
	}

	@Test
	public void failedCopyLeavesThePagesUnchanged() {
		reply(ID_2, new JsonObject().put("status", "rejected").put("reason", "copy.forbidden"));
		final JsonArray pages = new JsonArray().add(page("p1", ID_1)).add(page("p2", ID_2));
		final JsonArray before = pages.copy();

		assertEquals(ExercicesPageCopier.ERROR_FORBIDDEN,
				failure(copier.copyInPages(user, SOURCE_WIKI, pagesByTarget(TARGET_WIKI, pages))));
		assertEquals(before, pages);
	}

	@Test
	public void eachTargetWikiGetsItsOwnExercisesOneWikiAfterTheOther() {
		final JsonArray pages = new JsonArray().add(page("p1", ID_1)).add(page("p2", ID_2));
		final JsonArray pages2 = pages.copy();

		result(new ExercicesPageCopier(service, TIMEOUT, 4).copyInPages(user, SOURCE_WIKI,
				pagesByTarget(TARGET_WIKI, pages, TARGET_WIKI_2, pages2)));

		final List<String> asked = new ArrayList<>();
		for (final JsonObject copy : copies()) {
			asked.add(copy.getString("activityId") + "@" + copy.getString("resourceId"));
		}
		assertEquals(Arrays.asList(ID_1 + "@" + TARGET_WIKI, ID_2 + "@" + TARGET_WIKI,
				ID_1 + "@" + TARGET_WIKI_2, ID_2 + "@" + TARGET_WIKI_2), asked);
		assertEquals(page("p1", copyOf(ID_1, TARGET_WIKI)), pages.getJsonObject(0));
		assertEquals(page("p2", copyOf(ID_2, TARGET_WIKI)), pages.getJsonObject(1));
		assertEquals(page("p1", copyOf(ID_1, TARGET_WIKI_2)), pages2.getJsonObject(0));
		assertEquals(page("p2", copyOf(ID_2, TARGET_WIKI_2)), pages2.getJsonObject(1));
	}

	@Test
	public void failureForALaterTargetWikiLeavesEveryPageUnchanged() {
		final ExercicesPageCopier failing = new ExercicesPageCopier((subject, message, timeout) -> {
			service.requests.add(new JsonObject().put("subject", subject).put("message", message.copy()));
			return Future.succeededFuture(TARGET_WIKI_2.equals(message.getString("resourceId"))
					? new JsonObject().put("status", "rejected").put("reason", "copy.forbidden")
					: new JsonObject().put("status", "ok").put("activityId", ID_3));
		}, TIMEOUT, 10);
		final JsonArray pages = new JsonArray().add(page("p1", ID_1));
		final JsonArray pages2 = pages.copy();

		assertEquals(ExercicesPageCopier.ERROR_FORBIDDEN,
				failure(failing.copyInPages(user, SOURCE_WIKI,
						pagesByTarget(TARGET_WIKI, pages, TARGET_WIKI_2, pages2))));
		assertEquals(2, copies().size());
		assertEquals(page("p1", ID_1), pages.getJsonObject(0));
		assertEquals(page("p1", ID_1), pages2.getJsonObject(0));
	}

	@Test
	public void theLimitCountsTheCopiesOfAllTheTargetWikis() {
		final ExercicesPageCopier limited = new ExercicesPageCopier(service, TIMEOUT, 5);
		final JsonArray pages = new JsonArray().add(page("p1", ID_1, ID_2)).add(page("p2", ID_3, ID_1));

		assertEquals(ExercicesPageCopier.ERROR_TOO_MANY, failure(limited.copyInPages(user, SOURCE_WIKI,
				pagesByTarget(TARGET_WIKI, pages, TARGET_WIKI_2, pages.copy()))));
		assertTrue(service.requests.isEmpty());
		assertEquals(page("p1", ID_1, ID_2), pages.getJsonObject(0));

		// 3 exercises for 2 wikis within the limit
		result(new ExercicesPageCopier(service, TIMEOUT, 6).copyInPages(user, SOURCE_WIKI,
				pagesByTarget(TARGET_WIKI, pages, TARGET_WIKI_2, pages.copy())));
		assertEquals(6, copies().size());
	}
}
