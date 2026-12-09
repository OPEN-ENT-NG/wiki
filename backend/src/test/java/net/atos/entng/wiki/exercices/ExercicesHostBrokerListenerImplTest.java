package net.atos.entng.wiki.exercices;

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
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

@RunWith(VertxUnitRunner.class)
public class ExercicesHostBrokerListenerImplTest {
	private Vertx vertx;
	private ExercicesHostBrokerListenerImpl listener;
	private final Set<String> registeredSubjects = ConcurrentHashMap.newKeySet();

	@Before
	public void setUp(final TestContext context) {
		vertx = Vertx.vertx();
		// The broker module: acknowledges runtime subjects
		vertx.eventBus().<String>consumer(BrokerSubjectRegistration.ADD_ADDRESS, message -> {
			registeredSubjects.add(message.body());
			message.reply(new JsonObject().put("ok", true));
		});
		listener = new ExercicesHostBrokerListenerImpl(vertx, new ExercicesHostService(new SingleWikiStore()));
		listener.start().onComplete(context.asyncAssertSuccess());
	}

	@After
	public void tearDown(final TestContext context) {
		listener.stop();
		vertx.close().onComplete(context.asyncAssertSuccess());
	}

	@Test
	public void asksTheBrokerToProxyTheRightsSubject(final TestContext context) {
		final Async async = context.async();
		waitFor(() -> registeredSubjects.contains("wiki.exercices.rights"), async::complete, vertx, context);
	}

	@Test
	public void answersRightsWithTheBrokerEnvelope(final TestContext context) {
		// What the broker forwards from NATS, as bytes
		final JsonObject data = new JsonObject()
				.put("userId", "student")
				.put("groupIds", new JsonArray().add("class"))
				.put("resourceId", "wiki")
				.put("unknownField", "ignored");
		vertx.eventBus().<String>request("wiki.exercices.rights", data.encode().getBytes(StandardCharsets.UTF_8))
				.onComplete(context.asyncAssertSuccess(reply -> {
					final JsonObject body = new JsonObject(reply.body());
					context.assertNull(body.getValue("err"));
					context.assertEquals(new JsonObject().put("read", true).put("contrib", false).put("manage", false)
									.put("name", "Sciences"),
							body.getJsonObject("response"));
				}));
	}

	@Test
	public void answersTheOwner(final TestContext context) {
		final JsonObject data = new JsonObject().put("userId", "owner").put("groupIds", new JsonArray()).put("resourceId", "wiki");
		vertx.eventBus().<String>request("wiki.exercices.rights", data.encode().getBytes(StandardCharsets.UTF_8))
				.onComplete(context.asyncAssertSuccess(reply -> context.assertEquals(
						new JsonObject().put("read", true).put("contrib", true).put("manage", true).put("name", "Sciences"),
						new JsonObject(reply.body()).getJsonObject("response"))));
	}

	@Test
	public void strangerGetsNoRightAndNoName(final TestContext context) {
		final JsonObject data = new JsonObject().put("userId", "stranger").put("groupIds", new JsonArray().add("other"))
				.put("resourceId", "wiki");
		vertx.eventBus().<String>request("wiki.exercices.rights", data.encode().getBytes(StandardCharsets.UTF_8))
				.onComplete(context.asyncAssertSuccess(reply -> context.assertEquals(
						new JsonObject().put("read", false).put("contrib", false).put("manage", false),
						new JsonObject(reply.body()).getJsonObject("response"))));
	}

	@Test
	public void unknownWikiGivesNoRightRatherThanAnError(final TestContext context) {
		final JsonObject data = new JsonObject().put("userId", "owner").put("resourceId", "deleted");
		vertx.eventBus().<String>request("wiki.exercices.rights", data.encode().getBytes(StandardCharsets.UTF_8))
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
		final BrokerSubjectRegistration registration = new BrokerSubjectRegistration(other, "wiki.exercices.rights", 20, 20);
		registration.start();
		// The broker module starts after the wiki: the registration is retried, then renewed
		other.setTimer(100, id -> {
			final MessageConsumer<String> broker = other.eventBus().consumer(BrokerSubjectRegistration.ADD_ADDRESS, message -> {
				subjects.add(message.body());
				renewals[0]++;
				message.reply(new JsonObject().put("ok", true));
			});
			waitFor(() -> subjects.contains("wiki.exercices.rights") && renewals[0] >= 3, () -> {
				registration.stop();
				broker.unregister();
				other.close();
				async.complete();
			}, other, context);
		});
	}

	@Test
	public void refusedSubscriptionIsWithdrawnThenRetried(final TestContext context) {
		final Vertx other = Vertx.vertx();
		final Async async = context.async();
		final List<String> calls = new CopyOnWriteArrayList<>();
		// The broker module records the subject, then fails to subscribe while NATS is not ready
		other.eventBus().<String>consumer(BrokerSubjectRegistration.ADD_ADDRESS, message -> {
			calls.add("add");
			message.reply(calls.contains("remove")
					? new JsonObject().put("ok", true)
					: new JsonObject().put("ok", false).put("error", "NATS not ready"));
		});
		other.eventBus().<String>consumer(BrokerSubjectRegistration.REMOVE_ADDRESS, message -> {
			calls.add("remove");
			context.assertEquals("wiki.exercices.rights", message.body());
		});
		final BrokerSubjectRegistration registration = new BrokerSubjectRegistration(other, "wiki.exercices.rights", 20, 20);
		registration.start();
		// refused, withdrawn, subscribed, then renewed
		waitFor(() -> calls.size() >= 5, () -> {
			registration.stop();
			context.assertEquals(Arrays.asList("add", "remove", "add", "add", "add"), calls.subList(0, 5));
			other.close();
			async.complete();
		}, other, context);
	}

	@Test
	public void replyWithoutOkIsNotTakenForASubscription(final TestContext context) {
		final Vertx other = Vertx.vertx();
		final Async async = context.async();
		final int[] adds = {0};
		other.eventBus().<String>consumer(BrokerSubjectRegistration.ADD_ADDRESS, message -> {
			adds[0]++;
			message.reply(new JsonObject().put("error", "unexpected"));
		});
		final BrokerSubjectRegistration registration =
				new BrokerSubjectRegistration(other, "wiki.exercices.rights", 20, 1000000);
		registration.start();
		// retried every 20 ms, where a success would wait for the long renewal period
		waitFor(() -> adds[0] >= 3, () -> {
			registration.stop();
			other.close();
			async.complete();
		}, other, context);
	}

	private static void waitFor(final BooleanSupplier condition, final Runnable done,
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

	/** A wiki "Sciences" read by group "class", owned by "owner". */
	private static class SingleWikiStore implements ExercicesHostStore {
		@Override
		public Future<Optional<JsonObject>> findWiki(final String wikiId) {
			if (!"wiki".equals(wikiId)) {
				return Future.succeededFuture(Optional.empty());
			}
			return Future.succeededFuture(Optional.of(new JsonObject()
					.put("owner", new JsonObject().put("userId", "owner"))
					.put("title", "Sciences")
					.put("rights", new JsonArray().add("creator:owner").add("group:class:read"))));
		}
	}
}
