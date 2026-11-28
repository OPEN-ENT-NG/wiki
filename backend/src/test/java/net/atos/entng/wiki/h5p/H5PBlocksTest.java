package net.atos.entng.wiki.h5p;

import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class H5PBlocksTest {
	private static final String ID_1 = "0b6f9a4e-1c1d-4d8e-9a55-3f2b8c7d6e01";
	private static final String ID_2 = "7d1e2f30-aaaa-4bbb-8ccc-0123456789ab";

	private static JsonObject h5p(final String id) {
		return new JsonObject().put("type", "h5p").put("attrs", new JsonObject().put("contentId", id));
	}

	@Test
	public void removesTheNodesAtAnyDepthAndKeepsTheRest() {
		final JsonObject page = new JsonObject()
				.put("jsonContent", new JsonObject().put("type", "doc").put("content", new JsonArray()
						.add(new JsonObject().put("type", "paragraph"))
						.add(h5p(ID_1))
						.add(new JsonObject().put("type", "blockquote").put("content", new JsonArray().add(h5p(ID_2))))))
				.put("content", "<p>before</p><div class=\"h5p-activity\" data-h5p-id=\"" + ID_1
						+ "\"><a href=\"/h5p/embed/" + ID_1 + "\" target=\"_blank\" rel=\"noopener\">Activité</a></div>"
						+ "<div data-h5p-id=\"" + ID_2 + "\"></div><p>after</p>");

		final java.util.List<String> removed = H5PBlocks.removeFromPage(page);

		assertEquals(java.util.Arrays.asList(ID_1, ID_2), removed);
		assertEquals("<p>before</p><p>after</p>", page.getString("content"));
		final String json = page.getJsonObject("jsonContent").encode();
		assertFalse(json.contains("h5p"));
		assertTrue(json.contains("blockquote"));
		assertTrue(H5PContentIds.fromPage(page).isEmpty());
	}

	@Test
	public void aDocumentLeftEmptyKeepsAParagraph() {
		final JsonObject page = new JsonObject().put("jsonContent",
				new JsonObject().put("type", "doc").put("content", new JsonArray().add(h5p(ID_1))));

		H5PBlocks.removeFromPage(page);

		assertEquals("paragraph", page.getJsonObject("jsonContent").getJsonArray("content").getJsonObject(0).getString("type"));
	}

	@Test
	public void aPageWithoutActivityIsUntouched() {
		final JsonObject page = new JsonObject().put("content", "<p>text</p>")
				.put("jsonContent", new JsonObject().put("type", "doc").put("content", new JsonArray()));
		final JsonObject before = page.copy();

		assertEquals(Collections.emptyList(), H5PBlocks.removeFromPage(page));
		assertEquals(before.getString("content"), page.getString("content"));
		assertEquals("doc", page.getJsonObject("jsonContent").getString("type"));
		assertEquals(Collections.emptyList(), H5PBlocks.removeFromPage(null));
	}
}
