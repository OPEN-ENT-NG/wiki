package net.atos.entng.wiki.exercices;

import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;

public class ExercicesHostRightsTest {
	private static final ExercicesRightsResponse ALL = new ExercicesRightsResponse(true, true, true);
	private static final ExercicesRightsResponse CONTRIB = new ExercicesRightsResponse(true, true, false);
	private static final ExercicesRightsResponse READ = new ExercicesRightsResponse(true, false, false);
	private static final ExercicesRightsResponse NONE = ExercicesRightsResponse.NONE;

	/**
	 * Wiki owned by "owner", managed by group "managers" and user "coteacher", "contributor"
	 * contributes (with the read right the share panel always adds), group "class" reads.
	 */
	private static JsonObject wiki() {
		return new JsonObject()
				.put("_id", "wiki")
				.put("owner", new JsonObject().put("userId", "owner"))
				.put("rights", new JsonArray()
						.add("creator:owner")
						.add("group:managers:manager").add("group:managers:contrib").add("group:managers:read")
						.add("user:coteacher:manager").add("user:coteacher:contrib").add("user:coteacher:read")
						.add("user:contributor:contrib").add("user:contributor:read")
						.add("group:class:read"));
	}

	private static ExercicesRightsResponse rights(final String userId, final String... groupIds) {
		return ExercicesHostRights.compute(wiki(), userId, Arrays.asList(groupIds));
	}

	@Test
	public void ownerManagesTheExercises() {
		assertEquals(ALL, rights("owner"));
	}

	@Test
	public void ownerWithoutNormalizedRightsStillManages() {
		final JsonObject wiki = wiki();
		wiki.remove("rights");
		assertEquals(ALL, ExercicesHostRights.compute(wiki, "owner", Collections.emptyList()));
	}

	@Test
	public void managerThroughAUserShareManages() {
		assertEquals(ALL, rights("coteacher"));
	}

	@Test
	public void managerThroughAGroupManages() {
		assertEquals(ALL, rights("teacher", "other", "managers"));
	}

	@Test
	public void contributorEditsWithoutManaging() {
		assertEquals(CONTRIB, rights("contributor"));
	}

	@Test
	public void contributorRightAloneImpliesRead() {
		final JsonObject wiki = wiki();
		wiki.put("rights", new JsonArray().add("creator:owner").add("user:contributor:contrib"));
		assertEquals(CONTRIB, ExercicesHostRights.compute(wiki, "contributor", Collections.emptyList()));
	}

	@Test
	public void readerOfAGroupOnlyPlays() {
		assertEquals(READ, rights("student", "class"));
	}

	@Test
	public void userWithoutShareHasNoRight() {
		assertEquals(NONE, rights("stranger", "otherClass"));
		assertEquals(NONE, rights("stranger"));
	}

	@Test
	public void unknownWikiGivesNoRight() {
		assertEquals(NONE, ExercicesHostRights.compute(null, "owner", Collections.emptyList()));
	}

	@Test
	public void missingUserGivesNoRight() {
		assertEquals(NONE, rights(null, "managers"));
		assertEquals(NONE, rights(" ", "managers"));
	}

	@Test
	public void titleIsGivenToWhoCanRead() {
		final JsonObject wiki = wiki().put("title", "Sciences");
		assertEquals(new ExercicesRightsResponse(true, true, true, "Sciences"),
				ExercicesHostRights.compute(wiki, "owner", Collections.emptyList()));
		assertEquals(new ExercicesRightsResponse(true, true, false, "Sciences"),
				ExercicesHostRights.compute(wiki, "contributor", Collections.emptyList()));
		assertEquals(new ExercicesRightsResponse(true, false, false, "Sciences"),
				ExercicesHostRights.compute(wiki, "student", Collections.singletonList("class")));
	}

	@Test
	public void titleIsNotGivenToWhoCannotRead() {
		final JsonObject wiki = wiki().put("title", "Sciences");
		assertEquals(NONE, ExercicesHostRights.compute(wiki, "stranger", Collections.singletonList("otherClass")));
		assertEquals(NONE, ExercicesHostRights.compute(wiki, null, Collections.singletonList("class")));
	}

	@Test
	public void blankOrNonTextTitleGivesNoName() {
		assertEquals(READ, ExercicesHostRights.compute(wiki().put("title", "  "), "student",
				Collections.singletonList("class")));
		assertEquals(READ, ExercicesHostRights.compute(wiki().put("title", 42), "student",
				Collections.singletonList("class")));
		assertEquals(READ, ExercicesHostRights.compute(wiki().putNull("title"), "student",
				Collections.singletonList("class")));
	}

	@Test
	public void missingGroupsAreNoGroup() {
		assertEquals(NONE, ExercicesHostRights.compute(wiki(), "student", null));
		assertEquals(CONTRIB, ExercicesHostRights.compute(wiki(), "contributor", null));
	}
}
