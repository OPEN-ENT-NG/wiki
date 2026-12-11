package net.atos.entng.wiki.exercices;

import io.vertx.core.Vertx;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.unit.TestContext;
import io.vertx.ext.unit.junit.VertxUnitRunner;
import org.entcore.common.user.UserUtils;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@RunWith(VertxUnitRunner.class)
public class ExercicesUserProfilesTest {
	private Vertx vertx;
	/** Requests received by the fake session manager. */
	private final List<JsonObject> requests = new ArrayList<>();
	/** Session returned by the fake session manager, null for none. */
	private JsonObject session;

	@Before
	public void setUp() {
		vertx = Vertx.vertx();
		vertx.eventBus().<JsonObject>consumer(UserUtils.SESSION_ADDRESS, message -> {
			requests.add(message.body());
			message.reply(session == null
					? new JsonObject().put("status", "error").put("message", "not.found")
					: new JsonObject().put("status", "ok").put("session", session));
		});
	}

	@After
	public void tearDown(final TestContext context) {
		vertx.close().onComplete(context.asyncAssertSuccess());
	}

	@Test
	public void profileComesFromTheSessionOfTheUserEvenDisconnected(final TestContext context) {
		session = new JsonObject().put("userId", "u1").put("type", "Teacher");
		ExercicesUserProfiles.fromSessions(vertx.eventBus()).profileOf("u1").onComplete(context.asyncAssertSuccess(profile -> {
			context.assertEquals(Optional.of("Teacher"), profile);
			context.assertEquals("findByUserId", requests.get(0).getString("action"));
			context.assertEquals("u1", requests.get(0).getString("userId"));
			context.assertTrue(requests.get(0).getBoolean("allowDisconnectedUser"));
		}));
	}

	@Test
	public void userNotFoundHasNoProfile(final TestContext context) {
		ExercicesUserProfiles.fromSessions(vertx.eventBus()).profileOf("u1")
				.onComplete(context.asyncAssertSuccess(profile -> context.assertEquals(Optional.empty(), profile)));
	}

	@Test
	public void blankProfileIsNone(final TestContext context) {
		session = new JsonObject().put("userId", "u1").put("type", " ");
		ExercicesUserProfiles.fromSessions(vertx.eventBus()).profileOf("u1")
				.onComplete(context.asyncAssertSuccess(profile -> context.assertEquals(Optional.empty(), profile)));
	}

	@Test
	public void sessionWithoutProfileHasNone(final TestContext context) {
		session = new JsonObject().put("userId", "u1");
		ExercicesUserProfiles.fromSessions(vertx.eventBus()).profileOf("u1")
				.onComplete(context.asyncAssertSuccess(profile -> context.assertEquals(Optional.empty(), profile)));
	}
}
