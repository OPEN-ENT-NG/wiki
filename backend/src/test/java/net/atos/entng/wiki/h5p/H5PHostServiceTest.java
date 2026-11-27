package net.atos.entng.wiki.h5p;

import io.vertx.core.Future;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class H5PHostServiceTest {
	private FakeStore store;
	private H5PHostService service;

	@Before
	public void setUp() {
		store = new FakeStore();
		store.wikis.put("wiki", new JsonObject()
				.put("_id", "wiki")
				.put("owner", new JsonObject().put("userId", "owner"))
				.put("rights", new JsonArray().add("creator:owner").add("group:class:read").add("group:teachers:manager"))
				.put("pages", new JsonArray()
						.add(new JsonObject().put("_id", "page").put("isVisible", true).put("author", "owner"))
						.add(new JsonObject().put("_id", "hidden").put("isVisible", false).put("author", "owner"))));
		for (int i = 1; i <= 30; i++) {
			store.groups.put("student" + i, Collections.singletonList(i <= 25 ? "class" : "otherClass"));
		}
		store.groups.put("teacher", Collections.singletonList("teachers"));
		service = new H5PHostService(store);
	}

	@Test
	public void rightsUseTheGroupsOfTheRequest() {
		final H5PRightsResponse rights = service.rights(
				new H5PRightsRequest("student1", Collections.singletonList("class"), "wiki", "page")).result();
		assertEquals(new H5PRightsResponse(true, false, false), rights);
		assertTrue("the request carries the groups: no directory query", store.groupQueries.isEmpty());
	}

	@Test
	public void rightsOnAHiddenPage() {
		assertEquals(H5PRightsResponse.NONE, service.rights(
				new H5PRightsRequest("student1", Collections.singletonList("class"), "wiki", "hidden")).result());
		assertEquals(new H5PRightsResponse(true, true, true), service.rights(
				new H5PRightsRequest("teacher", Collections.singletonList("teachers"), "wiki", "hidden")).result());
	}

	@Test
	public void rightsOnAPageBeingCreatedAreTheWikiRights() {
		assertEquals(new H5PRightsResponse(true, true, true), service.rights(
				new H5PRightsRequest("owner", null, "wiki", null)).result());
	}

	@Test
	public void unknownWikiOrPageGivesNoRight() {
		assertEquals(H5PRightsResponse.NONE, service.rights(
				new H5PRightsRequest("owner", null, "unknown", null)).result());
		assertEquals(H5PRightsResponse.NONE, service.rights(
				new H5PRightsRequest("owner", null, "wiki", "unknown")).result());
		assertEquals(H5PRightsResponse.NONE, service.rights(
				new H5PRightsRequest("owner", null, null, null)).result());
	}

	@Test
	public void readersOfAClassResolveAllGroupsInOneQuery() {
		final List<String> userIds = new ArrayList<>();
		for (int i = 1; i <= 30; i++) {
			userIds.add("student" + i);
		}
		final List<String> readers = service.readers(new H5PReadersRequest("wiki", "page", userIds)).result().getReaders();

		assertEquals(25, readers.size());
		assertEquals(userIds.subList(0, 25), readers);
		assertEquals(1, store.wikiQueries);
		assertEquals(1, store.groupQueries.size());
		assertEquals(30, store.groupQueries.get(0).size());
	}

	@Test
	public void readersOfAHiddenPage() {
		final List<String> readers = service.readers(new H5PReadersRequest("wiki", "hidden",
				Arrays.asList("student1", "teacher", "owner"))).result().getReaders();
		assertEquals(Arrays.asList("teacher", "owner"), readers);
	}

	@Test
	public void readersOfAnUnknownWikiOrPageIsEmptyWithoutDirectoryQuery() {
		assertTrue(service.readers(new H5PReadersRequest("unknown", "page",
				Collections.singletonList("owner"))).result().getReaders().isEmpty());
		assertTrue(service.readers(new H5PReadersRequest("wiki", "unknown",
				Collections.singletonList("owner"))).result().getReaders().isEmpty());
		assertTrue(service.readers(new H5PReadersRequest("wiki", "page",
				Collections.emptyList())).result().getReaders().isEmpty());
		assertTrue(store.groupQueries.isEmpty());
	}

	private static class FakeStore implements H5PHostStore {
		final Map<String, JsonObject> wikis = new HashMap<>();
		final Map<String, List<String>> groups = new HashMap<>();
		final List<Collection<String>> groupQueries = new ArrayList<>();
		int wikiQueries;

		@Override
		public Future<Optional<JsonObject>> findWiki(final String wikiId) {
			wikiQueries++;
			return Future.succeededFuture(Optional.ofNullable(wikis.get(wikiId)).map(JsonObject::copy));
		}

		@Override
		public Future<Map<String, List<String>>> findGroupIds(final Collection<String> userIds) {
			groupQueries.add(new ArrayList<>(userIds));
			final Map<String, List<String>> result = new HashMap<>();
			userIds.forEach(userId -> {
				if (groups.containsKey(userId)) {
					result.put(userId, groups.get(userId));
				}
			});
			return Future.succeededFuture(result);
		}
	}
}
