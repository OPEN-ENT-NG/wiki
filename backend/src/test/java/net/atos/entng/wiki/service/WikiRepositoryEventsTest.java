package net.atos.entng.wiki.service;

import io.vertx.core.Vertx;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.unit.TestContext;
import io.vertx.ext.unit.junit.VertxUnitRunner;
import org.entcore.common.utils.Config;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(VertxUnitRunner.class)
public class WikiRepositoryEventsTest {
	private Vertx vertx;
	private WikiRepositoryEvents events;

	@Before
	public void setUp() {
		vertx = Vertx.vertx();
		Config.getInstance().setConfig(new JsonObject().put("path-prefix", "wiki"));
		events = new WikiRepositoryEvents(vertx);
	}

	@After
	public void tearDown(final TestContext context) {
		vertx.close().onComplete(context.asyncAssertSuccess());
	}

	@Test
	public void importReadsTheWikiDocuments(final TestContext context) {
		final Buffer wiki = new JsonObject().put("_id", "wiki").put("title", "exercice_x_y.h5p")
				.put("pages", new JsonArray()).toBuffer();
		context.assertTrue(events.filterMongoDocumentFile("/import/Wiki/Mon wiki", wiki));
		// named like a package, but a wiki document
		context.assertTrue(events.filterMongoDocumentFile("/import/Wiki/exercice_x_y.h5p", wiki));
	}

	@Test
	public void importSkipsThePackagesOfTheExercises(final TestContext context) {
		final Buffer pkg = Buffer.buffer(new byte[]{'P', 'K', 3, 4, 20, 0, 0, 0});
		context.assertFalse(events.filterMongoDocumentFile(
				"/import/Wiki/exercice_3f1c7c2a-0d4e-4c3b-9a43-111111111111_0b6f9a4e-1c1d-4d8e-9a55-3f2b8c7d6e01.h5p", pkg));
		// whatever its name
		context.assertFalse(events.filterMongoDocumentFile("/import/Wiki/renamed", pkg));
	}
}
