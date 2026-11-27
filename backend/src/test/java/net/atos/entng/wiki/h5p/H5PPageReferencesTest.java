package net.atos.entng.wiki.h5p;

import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;

public class H5PPageReferencesTest {
	private static final String ID_1 = "0b6f9a4e-1c1d-4d8e-9a55-3f2b8c7d6e01";
	private static final String ID_2 = "7d1e2f30-aaaa-4bbb-8ccc-0123456789ab";

	private RecordingH5PReferences references;

	@Before
	public void setUp() {
		references = new RecordingH5PReferences();
	}

	private static JsonObject page(final String id, final String... contentIds) {
		final JsonArray content = new JsonArray();
		for (final String contentId : contentIds) {
			content.add(new JsonObject().put("type", "h5p").put("attrs", new JsonObject().put("contentId", contentId)));
		}
		return new JsonObject().put("_id", id).put("jsonContent", new JsonObject().put("type", "doc").put("content", content));
	}

	@Test
	public void savedPageWithActivitiesIsSynchronized() {
		H5PPageReferences.pageSaved(references, "wiki", "page", Collections.emptyList(), Arrays.asList(ID_1, ID_2));
		assertEquals(Collections.singletonList("sync wiki page [" + ID_1 + ", " + ID_2 + "]"), references.calls);
	}

	@Test
	public void pageThatLostItsActivitiesIsSynchronizedWithAnEmptyList() {
		H5PPageReferences.pageSaved(references, "wiki", "page", Collections.singletonList(ID_1), Collections.emptyList());
		assertEquals(Collections.singletonList("sync wiki page []"), references.calls);
	}

	@Test
	public void pageWithoutActivityBeforeAndAfterSendsNothing() {
		H5PPageReferences.pageSaved(references, "wiki", "page", Collections.emptyList(), Collections.emptyList());
		H5PPageReferences.pageSaved(references, "wiki", "page", null, null);
		assertEquals(Collections.emptyList(), references.calls);
	}

	@Test
	public void failuresNeverReachTheCaller() {
		references.failure = "throw";
		H5PPageReferences.pageSaved(references, "wiki", "page", Collections.emptyList(), Collections.singletonList(ID_1));
		H5PPageReferences.pagesDeleted(references, "wiki", Arrays.asList("p1", "p2"));
		H5PPageReferences.wikisDeleted(references, Collections.singletonList("wiki"));
		references.failure = "future";
		H5PPageReferences.pageSaved(references, "wiki", "page", Collections.emptyList(), Collections.singletonList(ID_1));
		assertEquals(5, references.calls.size());
	}

	@Test
	public void createdPagesAreSynchronizedWhenTheyHoldActivities() {
		H5PPageReferences.pagesCreated(references, "target", new JsonArray()
				.add(page("copy", ID_1))
				.add(page("subpageCopy"))
				.add(page("otherCopy", ID_2, ID_1)));
		assertEquals(Arrays.asList(
				"sync target copy [" + ID_1 + "]",
				"sync target otherCopy [" + ID_2 + ", " + ID_1 + "]"), references.calls);
	}

	@Test
	public void replacedPagesAreSynchronizedAndRemovedPagesDeleted() {
		final JsonArray before = new JsonArray()
				.add(page("kept", ID_1))
				.add(page("removedWithActivity", ID_2))
				.add(page("removedWithout"));
		final JsonArray after = new JsonArray()
				.add(page("kept"))
				.add(page("new", ID_2))
				.add(page("newWithout"));

		H5PPageReferences.pagesReplaced(references, "wiki", before, after);

		assertEquals(Arrays.asList(
				"sync wiki kept []",
				"sync wiki new [" + ID_2 + "]",
				"delete wiki removedWithActivity"), references.calls);
	}

	@Test
	public void deletedPagesAndWikisAreDeleted() {
		H5PPageReferences.pagesDeleted(references, "wiki", Arrays.asList("p1", "p2"));
		H5PPageReferences.wikisDeleted(references, Arrays.asList("w1", "w2"));
		assertEquals(Arrays.asList("delete wiki p1", "delete wiki p2", "delete w1", "delete w2"), references.calls);
	}

	@Test
	public void transformerOutputIsReadFromItsJsonElseItsHtml() {
		final java.util.Map<String, Object> json = page("p", ID_2).getJsonObject("jsonContent").getMap();
		final fr.wseduc.transformer.to.ContentTransformerResponse withJson = new fr.wseduc.transformer.to.ContentTransformerResponse(
				1, "<div data-h5p-id=\"" + ID_1 + "\"></div>", json, "", "<div data-h5p-id=\"" + ID_1 + "\"></div>", json);
		final fr.wseduc.transformer.to.ContentTransformerResponse htmlOnly = new fr.wseduc.transformer.to.ContentTransformerResponse(
				1, "<div data-h5p-id=\"" + ID_1 + "\"></div>", null, "", "<div data-h5p-id=\"" + ID_1 + "\"></div>", null);

		assertEquals(Collections.singletonList(ID_2), H5PPageReferences.contentIdsOf(withJson));
		assertEquals(Collections.singletonList(ID_1), H5PPageReferences.contentIdsOf(htmlOnly));
		assertEquals(Collections.emptyList(), H5PPageReferences.contentIdsOf(null));
	}
}
