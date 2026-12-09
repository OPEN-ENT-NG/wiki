package net.atos.entng.wiki.exercices;

import io.vertx.core.Future;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ExercicesHostServiceTest {
	private FakeStore store;
	private ExercicesHostService service;

	@Before
	public void setUp() {
		store = new FakeStore();
		store.wikis.put("wiki", new JsonObject()
				.put("_id", "wiki")
				.put("owner", new JsonObject().put("userId", "owner"))
				.put("rights", new JsonArray().add("creator:owner").add("group:class:read")
						.add("user:contributor:contrib").add("group:teachers:manager")));
		service = new ExercicesHostService(store);
	}

	private ExercicesRightsResponse rights(final String userId, final List<String> groupIds, final String wikiId) {
		return service.rights(new ExercicesRightsRequest(userId, groupIds, wikiId)).result();
	}

	@Test
	public void owner() {
		assertEquals(new ExercicesRightsResponse(true, true, true), rights("owner", null, "wiki"));
	}

	@Test
	public void managerThroughTheGroupsOfTheRequest() {
		assertEquals(new ExercicesRightsResponse(true, true, true),
				rights("teacher", Collections.singletonList("teachers"), "wiki"));
	}

	@Test
	public void contributor() {
		assertEquals(new ExercicesRightsResponse(true, true, false), rights("contributor", null, "wiki"));
	}

	@Test
	public void reader() {
		assertEquals(new ExercicesRightsResponse(true, false, false),
				rights("student", Collections.singletonList("class"), "wiki"));
	}

	@Test
	public void noShare() {
		assertEquals(ExercicesRightsResponse.NONE, rights("stranger", Collections.singletonList("other"), "wiki"));
	}

	@Test
	public void titleOfAReadableWikiIsItsName() {
		store.wikis.get("wiki").put("title", "Sciences");
		assertEquals(new ExercicesRightsResponse(true, false, false, "Sciences"),
				rights("student", Collections.singletonList("class"), "wiki"));
		assertEquals(ExercicesRightsResponse.NONE, rights("stranger", Collections.singletonList("other"), "wiki"));
	}

	@Test
	public void unknownWiki() {
		assertEquals(ExercicesRightsResponse.NONE, rights("owner", null, "unknown"));
	}

	@Test
	public void incompleteRequestGivesNoRightWithoutReadingTheWiki() {
		assertEquals(ExercicesRightsResponse.NONE, rights("owner", null, null));
		assertEquals(ExercicesRightsResponse.NONE, rights(null, null, "wiki"));
		assertEquals(ExercicesRightsResponse.NONE, service.rights(null).result());
		assertTrue(store.queries.isEmpty());
	}

	@Test
	public void oneReadOfTheWiki() {
		rights("student", Collections.singletonList("class"), "wiki");
		assertEquals(Collections.singletonList("wiki"), store.queries);
	}

	private static class FakeStore implements ExercicesHostStore {
		final Map<String, JsonObject> wikis = new HashMap<>();
		final List<String> queries = new ArrayList<>();

		@Override
		public Future<Optional<JsonObject>> findWiki(final String wikiId) {
			queries.add(wikiId);
			return Future.succeededFuture(Optional.ofNullable(wikis.get(wikiId)).map(JsonObject::copy));
		}
	}
}
