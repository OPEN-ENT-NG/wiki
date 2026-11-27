package net.atos.entng.wiki.h5p;

import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;

public class H5PHostRightsTest {
	private static final H5PRightsResponse ALL = new H5PRightsResponse(true, true, true);
	private static final H5PRightsResponse CONTRIB = new H5PRightsResponse(true, true, false);
	private static final H5PRightsResponse READ = new H5PRightsResponse(true, false, false);
	private static final H5PRightsResponse NONE = H5PRightsResponse.NONE;

	/**
	 * Wiki owned by "owner", managed by group "managers", "contributor" contributes (with the
	 * read right the share panel always adds), group "class" reads.
	 * Page "visible" by "contributor", page "hidden" by "hiddenAuthor" (a contributor), page
	 * "hiddenByStranger" by a user without share, page "legacy" without visibility flag.
	 */
	private static JsonObject wiki() {
		return new JsonObject()
				.put("_id", "wiki")
				.put("owner", new JsonObject().put("userId", "owner"))
				.put("rights", new JsonArray()
						.add("creator:owner")
						.add("group:managers:manager").add("group:managers:contrib").add("group:managers:read")
						.add("user:contributor:contrib").add("user:contributor:read")
						.add("user:hiddenAuthor:contrib").add("user:hiddenAuthor:read")
						.add("group:class:read"))
				.put("pages", new JsonArray()
						.add(new JsonObject().put("_id", "visible").put("isVisible", true).put("author", "contributor"))
						.add(new JsonObject().put("_id", "hidden").put("isVisible", false).put("author", "hiddenAuthor"))
						.add(new JsonObject().put("_id", "hiddenByStranger").put("isVisible", false).put("author", "stranger"))
						.add(new JsonObject().put("_id", "legacy").put("author", "contributor")));
	}

	private static H5PRightsResponse rights(final String pageId, final String userId, final String... groupIds) {
		return H5PHostRights.compute(wiki(), pageId, userId, Arrays.asList(groupIds));
	}

	@Test
	public void ownerManagesTheWiki() {
		assertEquals(ALL, rights(null, "owner"));
		assertEquals(ALL, rights("visible", "owner"));
	}

	@Test
	public void managerThroughAGroupManagesTheWiki() {
		assertEquals(ALL, rights("visible", "teacher", "other", "managers"));
	}

	@Test
	public void contributorCreatesAndEditsWithoutManaging() {
		assertEquals(CONTRIB, rights(null, "contributor"));
		assertEquals(CONTRIB, rights("visible", "contributor"));
	}

	@Test
	public void contributorRightAloneImpliesRead() {
		final JsonObject wiki = wiki();
		wiki.put("rights", new JsonArray().add("creator:owner").add("user:contributor:contrib"));
		assertEquals(CONTRIB, H5PHostRights.compute(wiki, "visible", "contributor", Collections.emptyList()));
	}

	@Test
	public void readerOfAGroupOnlyReads() {
		assertEquals(READ, rights(null, "student", "class"));
		assertEquals(READ, rights("visible", "student", "class"));
	}

	@Test
	public void userWithoutShareHasNoRight() {
		assertEquals(NONE, rights(null, "stranger", "otherClass"));
		assertEquals(NONE, rights("visible", "stranger"));
	}

	@Test
	public void hiddenPageIsHiddenFromReadersAndOtherContributors() {
		assertEquals(NONE, rights("hidden", "student", "class"));
		assertEquals(NONE, rights("hidden", "contributor"));
	}

	@Test
	public void hiddenPageIsVisibleToManagers() {
		assertEquals(ALL, rights("hidden", "owner"));
		assertEquals(ALL, rights("hidden", "teacher", "managers"));
	}

	@Test
	public void hiddenPageIsVisibleToItsAuthor() {
		assertEquals(CONTRIB, rights("hidden", "hiddenAuthor"));
	}

	@Test
	public void authorOfAHiddenPageWithoutWikiRightSeesNothing() {
		assertEquals(NONE, rights("hiddenByStranger", "stranger"));
	}

	@Test
	public void authorWhoOnlyReadsTheWikiReadsTheirHiddenPage() {
		final JsonObject wiki = wiki();
		wiki.getJsonArray("pages").add(new JsonObject().put("_id", "byStudent").put("isVisible", false).put("author", "student"));
		assertEquals(READ, H5PHostRights.compute(wiki, "byStudent", "student", Collections.singletonList("class")));
	}

	@Test
	public void pageWithoutVisibilityFlagIsHidden() {
		assertEquals(NONE, rights("legacy", "student", "class"));
		assertEquals(CONTRIB, rights("legacy", "contributor"));
	}

	@Test
	public void unknownWikiOrPageGivesNoRight() {
		assertEquals(NONE, H5PHostRights.compute(null, "visible", "owner", Collections.emptyList()));
		assertEquals(NONE, rights("unknown", "owner"));
	}

	@Test
	public void missingUserGivesNoRight() {
		assertEquals(NONE, rights("visible", null, "managers"));
		assertEquals(NONE, rights("visible", "", "managers"));
	}

	@Test
	public void readersKeepsTheUsersWhoCanReadInRequestOrder() {
		final Map<String, List<String>> groups = new HashMap<>();
		groups.put("student1", Collections.singletonList("class"));
		groups.put("student2", Collections.singletonList("class"));
		groups.put("teacher", Arrays.asList("managers", "class"));
		final List<String> userIds = Arrays.asList("student2", "stranger", "teacher", "student1", "student2", "contributor");

		assertEquals(Arrays.asList("student2", "teacher", "student1", "contributor"),
				H5PHostRights.readers(wiki(), "visible", userIds, groups));
	}

	@Test
	public void readersOfAHiddenPageAreManagersAndAuthor() {
		final Map<String, List<String>> groups = new HashMap<>();
		groups.put("student1", Collections.singletonList("class"));
		groups.put("teacher", Collections.singletonList("managers"));
		final List<String> userIds = Arrays.asList("student1", "teacher", "hiddenAuthor", "contributor", "owner");

		assertEquals(Arrays.asList("teacher", "hiddenAuthor", "owner"),
				H5PHostRights.readers(wiki(), "hidden", userIds, groups));
	}

	@Test
	public void readersOfAnUnknownPageIsEmpty() {
		assertEquals(Collections.emptyList(),
				H5PHostRights.readers(wiki(), "unknown", Collections.singletonList("owner"), new HashMap<>()));
		assertEquals(Collections.emptyList(),
				H5PHostRights.readers(null, "visible", Collections.singletonList("owner"), new HashMap<>()));
	}
}
