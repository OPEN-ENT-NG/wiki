package net.atos.entng.wiki.exercices;

import fr.wseduc.mongodb.MongoDb;
import fr.wseduc.webutils.security.SecuredAction;
import io.vertx.core.Vertx;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.unit.TestContext;
import io.vertx.ext.unit.junit.VertxUnitRunner;
import org.entcore.common.share.ShareNormalizer;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

@RunWith(VertxUnitRunner.class)
public class DefaultExercicesHostStoreTest {
	private static final String MONGO_ADDRESS = "test.wiki.exercices.host.mongo";
	private static final String READ = "net-atos-entng-wiki-controllers-WikiController|getWiki";
	private static final String CONTRIB = "net-atos-entng-wiki-controllers-WikiController|updatePage";
	private static final String MANAGER = "net-atos-entng-wiki-controllers-WikiController|shareWiki";

	private Vertx vertx;
	private DefaultExercicesHostStore store;
	private final List<JsonObject> requests = new ArrayList<>();
	/** Reply of the fake persistor. */
	private JsonObject reply;

	@Before
	public void setUp() {
		vertx = Vertx.vertx();
		vertx.eventBus().<JsonObject>consumer(MONGO_ADDRESS, message -> {
			requests.add(message.body());
			message.reply(reply);
		});
		MongoDb.getInstance().init(vertx.eventBus(), MONGO_ADDRESS);
		final Map<String, SecuredAction> actions = new HashMap<>();
		actions.put(READ, new SecuredAction(READ, "wiki.read", "RESOURCE"));
		actions.put(CONTRIB, new SecuredAction(CONTRIB, "wiki.contrib", "RESOURCE"));
		actions.put(MANAGER, new SecuredAction(MANAGER, "wiki.manager", "RESOURCE"));
		store = new DefaultExercicesHostStore("wiki", new ShareNormalizer(actions), MongoDb.getInstance());
	}

	@After
	public void tearDown(final TestContext context) {
		vertx.close().onComplete(context.asyncAssertSuccess());
	}

	@Test
	public void readsOwnerAndSharesOnlyThenNormalizesTheRights(final TestContext context) {
		reply = new JsonObject().put("status", "ok").put("result", new JsonObject()
				.put("_id", "wiki")
				.put("owner", new JsonObject().put("userId", "owner"))
				.put("title", "Sciences")
				.put("shared", new JsonArray()
						.add(new JsonObject().put("userId", "student").put(READ, true))
						.add(new JsonObject().put("userId", "contributor").put(READ, true).put(CONTRIB, true))
						.add(new JsonObject().put("groupId", "teachers").put(READ, true).put(CONTRIB, true).put(MANAGER, true))));

		store.findWiki("wiki").onComplete(context.asyncAssertSuccess(wiki -> {
			final JsonObject request = requests.get(0);
			context.assertEquals("findone", request.getString("action"));
			context.assertEquals("wiki", request.getString("collection"));
			context.assertTrue(request.getJsonObject("matcher").encode().contains("\"wiki\""));
			// pages are never loaded
			context.assertEquals(new JsonObject().put("owner", 1).put("title", 1).put("shared", 1),
					request.getJsonObject("keys"));

			context.assertEquals(new HashSet<>(Arrays.asList("creator:owner", "user:student:read",
					"user:contributor:read", "user:contributor:contrib", "group:teachers:read",
					"group:teachers:contrib", "group:teachers:manager")),
					new HashSet<>(wiki.get().getJsonArray("rights").getList()));
			// as the Exercices service will see them
			context.assertEquals(new ExercicesRightsResponse(true, false, false, "Sciences"),
					ExercicesHostRights.compute(wiki.get(), "student", null));
			context.assertEquals(new ExercicesRightsResponse(true, true, true, "Sciences"),
					ExercicesHostRights.compute(wiki.get(), "teacher", Arrays.asList("teachers")));
		}));
	}

	@Test
	public void unknownWikiIsEmpty(final TestContext context) {
		reply = new JsonObject().put("status", "ok");
		store.findWiki("deleted").onComplete(context.asyncAssertSuccess(wiki -> context.assertFalse(wiki.isPresent())));
	}

	@Test
	public void databaseErrorFails(final TestContext context) {
		reply = new JsonObject().put("status", "error").put("message", "timeout");
		store.findWiki("wiki").onComplete(context.asyncAssertFailure());
	}
}
