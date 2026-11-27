package net.atos.entng.wiki.h5p;

import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;

public class H5PContentIdsTest {
	private static final String ID_1 = "0b6f9a4e-1c1d-4d8e-9a55-3f2b8c7d6e01";
	private static final String ID_2 = "7d1e2f30-aaaa-4bbb-8ccc-0123456789ab";
	private static final String ID_3 = "F00DCAFE-1234-4567-89AB-CDEF01234567";

	private static JsonObject h5p(final Object contentId) {
		return new JsonObject().put("type", "h5p").put("attrs", new JsonObject().put("contentId", contentId));
	}

	private static JsonObject node(final String type, final JsonObject... children) {
		return new JsonObject().put("type", type).put("content", new JsonArray(Arrays.asList((Object[]) children)));
	}

	@Test
	public void findsTheH5PNodesOfTheTiptapDocumentInOrder() {
		final JsonObject doc = node("doc",
				node("paragraph", new JsonObject().put("type", "text").put("text", "Intro")),
				h5p(ID_2),
				node("bulletList", node("listItem", node("paragraph"), h5p(ID_1))),
				node("columns", node("column", h5p(ID_3))));

		assertEquals(Arrays.asList(ID_2, ID_1, ID_3), H5PContentIds.fromJsonContent(doc));
	}

	@Test
	public void keepsEachActivityOnce() {
		final JsonObject doc = node("doc", h5p(ID_1), h5p(ID_2), h5p(ID_1));
		assertEquals(Arrays.asList(ID_1, ID_2), H5PContentIds.fromJsonContent(doc));
	}

	@Test
	public void ignoresNodesThatAreNotActivitiesAndInvalidIds() {
		final JsonObject doc = node("doc",
				h5p(null),
				h5p("not-a-uuid"),
				h5p("javascript:alert(1)"),
				h5p(42),
				new JsonObject().put("type", "h5p"),
				new JsonObject().put("type", "image").put("attrs", new JsonObject().put("contentId", ID_1)),
				h5p(ID_2));

		assertEquals(Collections.singletonList(ID_2), H5PContentIds.fromJsonContent(doc));
	}

	@Test
	public void emptyOrMissingContentHasNoActivity() {
		assertEquals(Collections.emptyList(), H5PContentIds.fromJsonContent(null));
		assertEquals(Collections.emptyList(), H5PContentIds.fromJsonContent(new JsonObject()));
		assertEquals(Collections.emptyList(), H5PContentIds.fromHtml(null));
		assertEquals(Collections.emptyList(), H5PContentIds.fromHtml(""));
		assertEquals(Collections.emptyList(), H5PContentIds.fromPage(null));
		assertEquals(Collections.emptyList(), H5PContentIds.fromPage(new JsonObject()));
	}

	@Test
	public void readsTheHtmlBlocks() {
		final String html = "<p>Intro</p>"
				+ "<div class=\"h5p-activity\" data-h5p-id=\"" + ID_1 + "\"><a href=\"/h5p/embed/" + ID_1 + "\">Activité</a></div>"
				+ "<div data-h5p-id='" + ID_2 + "'></div>"
				+ "<div data-h5p-id=\"bad\"></div>"
				+ "<div class=\"h5p-activity\" data-h5p-id=\"" + ID_1 + "\"></div>";

		assertEquals(Arrays.asList(ID_1, ID_2), H5PContentIds.fromHtml(html));
	}

	@Test
	public void storedPagePrefersTheTiptapJson() {
		final JsonObject page = new JsonObject()
				.put("content", "<div data-h5p-id=\"" + ID_1 + "\"></div>")
				.put("jsonContent", node("doc", h5p(ID_2)));
		assertEquals(Collections.singletonList(ID_2), H5PContentIds.fromPage(page));
	}

	@Test
	public void storedPageWithoutJsonFallsBackToItsHtml() {
		final JsonObject page = new JsonObject().put("content", "<div data-h5p-id=\"" + ID_1 + "\"></div>");
		assertEquals(Collections.singletonList(ID_1), H5PContentIds.fromPage(page));
	}
}
