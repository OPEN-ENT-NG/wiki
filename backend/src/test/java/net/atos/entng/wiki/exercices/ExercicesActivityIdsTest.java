package net.atos.entng.wiki.exercices;

import io.vertx.core.buffer.Buffer;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ExercicesActivityIdsTest {
	private static final String ID_1 = "0b6f9a4e-1c1d-4d8e-9a55-3f2b8c7d6e01";
	private static final String ID_2 = "7d1e2f30-aaaa-4bbb-8ccc-0123456789ab";
	private static final String ID_3 = "11111111-2222-4333-8444-555555555555";
	private static final String NEW_1 = "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee";

	/** An exercise block as the editor renders it. */
	private static String block(final String id) {
		return "<div data-type=\"h5p\" data-activity-id=\"" + id + "\"><a href=\"/exercices/embed/" + id
				+ "\" target=\"_blank\" rel=\"noopener\">Activité interactive</a></div>";
	}

	private static JsonObject node(final String id) {
		return new JsonObject().put("type", "h5p").put("attrs", new JsonObject().put("activityId", id));
	}

	private static JsonObject doc(final JsonObject... nodes) {
		return new JsonObject().put("type", "doc").put("content", new JsonArray(Arrays.asList((Object[]) nodes)));
	}

	@Test
	public void idsOfTheHtml() {
		final String html = "<p>intro</p>" + block(ID_1) + "<p>" + ID_3 + "</p>" + block(ID_2) + block(ID_1)
				+ "<div data-activity-id='" + ID_3.toUpperCase() + "'></div>";
		assertEquals(Arrays.asList(ID_1, ID_2, ID_3), ExercicesActivityIds.fromHtml(html));
		assertEquals(Collections.emptyList(), ExercicesActivityIds.fromHtml("<div data-activity-id=\"not-an-id\"></div>"));
		assertEquals(Collections.emptyList(), ExercicesActivityIds.fromHtml(null));
	}

	@Test
	public void idsOfTheJsonAtAnyDepth() {
		final JsonObject json = doc(
				new JsonObject().put("type", "paragraph").put("content", new JsonArray()
						.add(new JsonObject().put("type", "text").put("text", ID_3))),
				node(ID_1),
				new JsonObject().put("type", "bulletList").put("content", new JsonArray()
						.add(new JsonObject().put("type", "listItem").put("content", new JsonArray().add(node(ID_2))))),
				node("not-an-id"),
				new JsonObject().put("type", "image").put("attrs", new JsonObject().put("activityId", ID_3)));
		assertEquals(Arrays.asList(ID_1, ID_2), ExercicesActivityIds.fromJsonContent(json));
	}

	@Test
	public void idsOfThePagesFromBothJsonAndHtml() {
		final JsonArray pages = new JsonArray()
				.add(new JsonObject().put("_id", "p1").put("content", block(ID_1)).put("jsonContent", doc(node(ID_1))))
				.add(new JsonObject().put("_id", "p2").put("content", block(ID_2)))
				.add(new JsonObject().put("_id", "p3").put("jsonContent", doc(node(ID_3))))
				.add(new JsonObject().put("_id", "p4").put("content", "<p>no exercise</p>"));
		assertEquals(Arrays.asList(ID_1, ID_2, ID_3), ExercicesActivityIds.fromPages(pages));
		assertEquals(Collections.emptyList(), ExercicesActivityIds.fromPages(null));
	}

	@Test
	public void replacesTheIdsOfTheHtml() {
		final Map<String, String> newIds = Collections.singletonMap(ID_1, NEW_1);
		final String html = block(ID_1) + block(ID_2) + "<p>" + ID_1 + "x</p>";

		assertEquals(block(NEW_1) + block(ID_2) + "<p>" + NEW_1 + "x</p>", ExercicesActivityIds.replaceInString(html, newIds));
		// part of a longer hexadecimal string: not an id
		final String longer = "abc" + ID_1 + "0";
		assertEquals(longer, ExercicesActivityIds.replaceInString(longer, newIds));
	}

	@Test
	public void uuidStuckToHexadecimalCharactersIsNotAnId() {
		final Map<String, String> newIds = Collections.singletonMap(ID_1, NEW_1);
		for (final String value : new String[]{"f" + ID_1, ID_1 + "a", "0" + ID_1 + "0", "<p>abc" + ID_1 + "</p>"}) {
			assertEquals(value, ExercicesActivityIds.replaceInString(value, newIds));
		}
		// stuck to anything else, it is one
		assertEquals("x" + NEW_1 + "-thumbnail", ExercicesActivityIds.replaceInString("x" + ID_1 + "-thumbnail", newIds));
		assertEquals(Collections.emptyList(), ExercicesActivityIds.fromHtml("<div data-activity-id=\"" + ID_1 + "0\"></div>"));
	}

	@Test
	public void newIdIsWrittenAsIsEvenWithRegexCharacters() {
		final String strange = "$1\\$0\\";
		final Map<String, String> newIds = Collections.singletonMap(ID_1, strange);
		assertEquals("<p>" + strange + "</p>", ExercicesActivityIds.replaceInString("<p>" + ID_1 + "</p>", newIds));
		final JsonObject json = doc(node(ID_1));
		assertTrue(ExercicesActivityIds.replaceInJson(json, newIds));
		assertEquals(strange, json.getJsonArray("content").getJsonObject(0).getJsonObject("attrs").getString("activityId"));
	}

	@Test
	public void upperCaseIdsAreFoundAndReplaced() {
		final String upper = ID_1.toUpperCase();
		final Map<String, String> newIds = Collections.singletonMap(ID_1, NEW_1);

		assertEquals(Collections.singletonList(ID_1), ExercicesActivityIds.fromHtml(block(upper)));
		assertEquals(Collections.singletonList(ID_1), ExercicesActivityIds.fromJsonContent(doc(node(upper))));

		final JsonObject page = new JsonObject().put("_id", "p1").put("content", block(upper))
				.put("jsonContent", doc(node(upper)));
		assertTrue(ExercicesActivityIds.replaceInPage(page, newIds));
		assertEquals(block(NEW_1), page.getString("content"));
		assertEquals(doc(node(NEW_1)), page.getJsonObject("jsonContent"));
	}

	@Test
	public void replacesTheIdsOfTheJson() {
		final JsonObject json = doc(node(ID_1), node(ID_2),
				new JsonObject().put("type", "paragraph").put("content", new JsonArray()
						.add(new JsonObject().put("type", "text").put("text", "lien")
								.put("marks", new JsonArray().add(new JsonObject().put("type", "link")
										.put("attrs", new JsonObject().put("href", "/exercices/embed/" + ID_1)))))));
		final Map<String, String> newIds = Collections.singletonMap(ID_1, NEW_1);

		assertTrue(ExercicesActivityIds.replaceInJson(json, newIds));
		assertEquals(Arrays.asList(NEW_1, ID_2), ExercicesActivityIds.fromJsonContent(json));
		assertTrue(json.encode().contains("/exercices/embed/" + NEW_1));
		assertFalse(json.encode().contains(ID_1));
		assertFalse(ExercicesActivityIds.replaceInJson(json, newIds));
	}

	@Test
	public void replaceInPageTellsWhetherThePageChanged() {
		final Map<String, String> newIds = new HashMap<>();
		newIds.put(ID_1, NEW_1);
		final JsonObject page = new JsonObject().put("_id", "p1").put("content", block(ID_1) + block(ID_2))
				.put("jsonContent", doc(node(ID_1), node(ID_2)));

		assertTrue(ExercicesActivityIds.replaceInPage(page, newIds));
		assertEquals(block(NEW_1) + block(ID_2), page.getString("content"));
		assertEquals(doc(node(NEW_1), node(ID_2)), page.getJsonObject("jsonContent"));

		final JsonObject untouched = new JsonObject().put("_id", "p2").put("content", block(ID_2));
		assertFalse(ExercicesActivityIds.replaceInPage(untouched, newIds));
		assertFalse(ExercicesActivityIds.replaceInPage(page, Collections.emptyMap()));
	}

	@Test
	public void packageFileNames() {
		final String name = ExercicesArchiveFiles.fileName("3f1c7c2a-0d4e-4c3b-9a43-111111111111", ID_1).get();
		assertEquals("exercice_3f1c7c2a-0d4e-4c3b-9a43-111111111111_" + ID_1 + ".h5p", name);
		final ExercicesArchiveFiles.PackageFile file = ExercicesArchiveFiles.parse(name).get();
		assertEquals("3f1c7c2a-0d4e-4c3b-9a43-111111111111", file.getWikiId());
		assertEquals(ID_1, file.getActivityId());

		assertEquals(Optional.empty(), ExercicesArchiveFiles.fileName("../wiki", ID_1));
		assertEquals(Optional.empty(), ExercicesArchiveFiles.fileName("wiki", "not-an-id"));
		assertFalse(ExercicesArchiveFiles.parse("Mon wiki").isPresent());
		assertFalse(ExercicesArchiveFiles.parse("exercice_wiki_" + ID_1 + ".json").isPresent());
		assertFalse(ExercicesArchiveFiles.parse("Documents").isPresent());
	}

	@Test
	public void packagesAreZipArchivesAndWikiDocumentsAreNot() {
		assertTrue(ExercicesArchiveFiles.isZip(FakeExercicesService.packageOf("quiz", 10)));
		assertFalse(ExercicesArchiveFiles.isZip(new JsonObject().put("_id", "wiki").toBuffer()));
		assertFalse(ExercicesArchiveFiles.isZip(Buffer.buffer("PK")));
		assertFalse(ExercicesArchiveFiles.isZip(null));
	}
}
