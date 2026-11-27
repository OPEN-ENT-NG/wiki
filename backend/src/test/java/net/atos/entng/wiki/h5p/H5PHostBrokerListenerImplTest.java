package net.atos.entng.wiki.h5p;

import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.eventbus.MessageConsumer;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.unit.Async;
import io.vertx.ext.unit.TestContext;
import io.vertx.ext.unit.junit.VertxUnitRunner;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@RunWith(VertxUnitRunner.class)
public class H5PHostBrokerListenerImplTest {
	private Vertx vertx;
	private H5PHostBrokerListenerImpl listener;
	private final Set<String> registeredSubjects = ConcurrentHashMap.newKeySet();

	@Before
	public void setUp(final TestContext context) {
		vertx = Vertx.vertx();
		// The broker module: acknowledges runtime subjects
		vertx.eventBus().<String>consumer(BrokerSubjectRegistration.ADD_ADDRESS, message -> {
			registeredSubjects.add(message.body());
			message.reply(new JsonObject().put("ok", true));
		});
		listener = new H5PHostBrokerListenerImpl(vertx, new H5PHostService(new SingleWikiStore()));
		listener.start().onComplete(context.asyncAssertSuccess());
	}

	@After
	public void tearDown(final TestContext context) {
		listener.stop();
		vertx.close().onComplete(context.asyncAssertSuccess());
	}

	@Test
	public void asksTheBrokerToProxyBothSubjects(final TestContext context) {
		final Async async = context.async();
		waitFor(() -> registeredSubjects.contains("wiki.h5p.rights") && registeredSubjects.contains("wiki.h5p.readers"),
				async, context);
	}

	@Test
	public void answersRightsWithTheBrokerEnvelope(final TestContext context) {
		// What the broker forwards from NATS: the "data" of the NestJS packet, as bytes
		final JsonObject data = new JsonObject()
				.put("userId", "student")
				.put("groupIds", new JsonArray().add("class"))
				.put("wikiId", "wiki")
				.put("pageId", "page")
				.put("unknownField", "ignored");
		vertx.eventBus().<String>request("wiki.h5p.rights", data.encode().getBytes(StandardCharsets.UTF_8))
				.onComplete(context.asyncAssertSuccess(reply -> {
					final JsonObject body = new JsonObject(reply.body());
					context.assertNull(body.getValue("err"));
					context.assertEquals(new JsonObject().put("read", true).put("contrib", false).put("manage", false),
							body.getJsonObject("response"));
				}));
	}

	@Test
	public void answersRightsOfAPageBeingCreated(final TestContext context) {
		final JsonObject data = new JsonObject().put("userId", "owner").put("groupIds", new JsonArray()).put("wikiId", "wiki");
		vertx.eventBus().<String>request("wiki.h5p.rights", data.encode().getBytes(StandardCharsets.UTF_8))
				.onComplete(context.asyncAssertSuccess(reply -> context.assertEquals(
						new JsonObject().put("read", true).put("contrib", true).put("manage", true),
						new JsonObject(reply.body()).getJsonObject("response"))));
	}

	@Test
	public void answersReaders(final TestContext context) {
		final JsonObject data = new JsonObject()
				.put("wikiId", "wiki")
				.put("pageId", "page")
				.put("userIds", new JsonArray().add("student").add("stranger").add("owner"));
		vertx.eventBus().<String>request("wiki.h5p.readers", data.encode().getBytes(StandardCharsets.UTF_8))
				.onComplete(context.asyncAssertSuccess(reply -> context.assertEquals(
						new JsonObject().put("readers", new JsonArray().add("student").add("owner")),
						new JsonObject(reply.body()).getJsonObject("response"))));
	}

	@Test
	public void unknownWikiGivesNoRightRatherThanAnError(final TestContext context) {
		final JsonObject data = new JsonObject().put("userId", "owner").put("wikiId", "deleted").put("pageId", "page");
		vertx.eventBus().<String>request("wiki.h5p.rights", data.encode().getBytes(StandardCharsets.UTF_8))
				.onComplete(context.asyncAssertSuccess(reply -> context.assertEquals(
						new JsonObject().put("read", false).put("contrib", false).put("manage", false),
						new JsonObject(reply.body()).getJsonObject("response"))));
	}

	@Test
	public void registrationWaitsForTheBrokerModule(final TestContext context) {
		final Vertx other = Vertx.vertx();
		final Async async = context.async();
		final Set<String> subjects = ConcurrentHashMap.newKeySet();
		final int[] renewals = {0};
		final BrokerSubjectRegistration registration = new BrokerSubjectRegistration(other, "wiki.h5p.rights", 20, 20);
		registration.start();
		// The broker module starts after the wiki: the registration is retried, then renewed
		other.setTimer(100, id -> {
			final MessageConsumer<String> broker = other.eventBus().consumer(BrokerSubjectRegistration.ADD_ADDRESS, message -> {
				subjects.add(message.body());
				renewals[0]++;
				message.reply(new JsonObject().put("ok", true));
			});
			waitFor(() -> subjects.contains("wiki.h5p.rights") && renewals[0] >= 3, () -> {
				registration.stop();
				broker.unregister();
				other.close();
				async.complete();
			}, other, context);
		});
	}

	private void waitFor(final java.util.function.BooleanSupplier condition, final Async async, final TestContext context) {
		waitFor(condition, async::complete, vertx, context);
	}

	private static void waitFor(final java.util.function.BooleanSupplier condition, final Runnable done,
								final Vertx vertx, final TestContext context) {
		final long start = System.currentTimeMillis();
		vertx.setPeriodic(10, id -> {
			if (condition.getAsBoolean()) {
				vertx.cancelTimer(id);
				done.run();
			} else if (System.currentTimeMillis() - start > 5000) {
				vertx.cancelTimer(id);
				context.fail("condition not met within 5 s");
			}
		});
	}

	/** A wiki read by group "class", owned by "owner", with a visible page. */
	private static class SingleWikiStore implements H5PHostStore {
		@Override
		public Future<Optional<JsonObject>> findWiki(final String wikiId) {
			if (!"wiki".equals(wikiId)) {
				return Future.succeededFuture(Optional.empty());
			}
			return Future.succeededFuture(Optional.of(new JsonObject()
					.put("owner", new JsonObject().put("userId", "owner"))
					.put("rights", new JsonArray().add("creator:owner").add("group:class:read"))
					.put("pages", new JsonArray().add(new JsonObject().put("_id", "page").put("isVisible", true)))));
		}

		@Override
		public Future<Map<String, List<String>>> findGroupIds(final Collection<String> userIds) {
			final Map<String, List<String>> groups = new HashMap<>();
			groups.put("student", Collections.singletonList("class"));
			return Future.succeededFuture(groups);
		}
	}
}
