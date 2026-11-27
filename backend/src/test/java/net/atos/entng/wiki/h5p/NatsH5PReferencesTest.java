package net.atos.entng.wiki.h5p;

import io.vertx.core.Vertx;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.unit.TestContext;
import io.vertx.ext.unit.junit.VertxUnitRunner;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@RunWith(VertxUnitRunner.class)
public class NatsH5PReferencesTest {
	private static final String ID_1 = "0b6f9a4e-1c1d-4d8e-9a55-3f2b8c7d6e01";
	private static final String ID_2 = "7d1e2f30-aaaa-4bbb-8ccc-0123456789ab";

	private Vertx vertx;
	private NatsH5PReferences references;
	/** Requests received by the fake broker module. */
	private final List<JsonObject> requests = new ArrayList<>();
	/** Raw NATS reply of the H5P service, as the broker module returns it. */
	private String reply;

	@Before
	public void setUp() {
		vertx = Vertx.vertx();
		reply = "{\"updated\":2}";
		vertx.eventBus().<JsonObject>consumer(NatsH5PReferences.BROKER_REQUEST_ADDRESS, message -> {
			requests.add(message.body());
			message.reply(reply);
		});
		references = new NatsH5PReferences(vertx, 5000);
	}

	@After
	public void tearDown(final TestContext context) {
		vertx.close().onComplete(context.asyncAssertSuccess());
	}

	@Test
	public void syncSendsTheActivitiesOfThePage(final TestContext context) {
		references.sync("wiki", "page", Arrays.asList(ID_1, ID_2)).onComplete(context.asyncAssertSuccess(v -> {
			context.assertEquals(1, requests.size());
			final JsonObject request = requests.get(0);
			context.assertEquals("h5p.references.sync", request.getString("subject"));
			context.assertEquals(5000L, request.getLong("timeout"));
			context.assertEquals(new JsonObject()
					.put("app", "wiki")
					.put("resource", "wiki")
					.put("sub", "page")
					.put("contentIds", new JsonArray().add(ID_1).add(ID_2)),
					new JsonObject(request.getString("message")));
		}));
	}

	@Test
	public void syncOfAPageWithoutActivitySendsAnEmptyList(final TestContext context) {
		references.sync("wiki", "page", Collections.emptyList()).onComplete(context.asyncAssertSuccess(v ->
				context.assertEquals(new JsonArray(),
						new JsonObject(requests.get(0).getString("message")).getJsonArray("contentIds"))));
	}

	@Test
	public void deletePageSendsTheSub(final TestContext context) {
		reply = "{\"deleted\":1}";
		references.deletePage("wiki", "page").onComplete(context.asyncAssertSuccess(v -> {
			context.assertEquals("h5p.references.delete", requests.get(0).getString("subject"));
			context.assertEquals(new JsonObject().put("app", "wiki").put("resource", "wiki").put("sub", "page"),
					new JsonObject(requests.get(0).getString("message")));
		}));
	}

	@Test
	public void deleteWikiSendsNoSub(final TestContext context) {
		references.deleteWiki("wiki").onComplete(context.asyncAssertSuccess(v -> {
			final JsonObject message = new JsonObject(requests.get(0).getString("message"));
			context.assertEquals(new JsonObject().put("app", "wiki").put("resource", "wiki"), message);
			context.assertFalse(message.containsKey("sub"));
		}));
	}

	@Test
	public void wrappedReplyIsAccepted(final TestContext context) {
		reply = "{\"response\":{\"updated\":2},\"err\":null,\"isDisposed\":true}";
		references.sync("wiki", "page", Collections.singletonList(ID_1)).onComplete(context.asyncAssertSuccess());
	}

	@Test
	public void errorReplyFails(final TestContext context) {
		reply = "{\"response\":null,\"err\":{\"message\":\"h5p-content-not-found\"}}";
		references.sync("wiki", "page", Collections.singletonList(ID_1)).onComplete(context.asyncAssertFailure(e ->
				context.assertEquals("h5p-content-not-found", e.getMessage())));
	}

	@Test
	public void emptyReplyFails(final TestContext context) {
		// what a failed NestJS handler sends through edifice-nestjs-core's serializer
		reply = "";
		references.deleteWiki("wiki").onComplete(context.asyncAssertFailure());
	}

	@Test
	public void unavailableBrokerFails(final TestContext context) {
		final Vertx other = Vertx.vertx();
		new NatsH5PReferences(other, 200).sync("wiki", "page", Collections.singletonList(ID_1))
				.onComplete(context.asyncAssertFailure(e -> other.close()));
	}
}
