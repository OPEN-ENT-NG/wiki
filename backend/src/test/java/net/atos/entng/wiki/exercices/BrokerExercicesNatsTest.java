package net.atos.entng.wiki.exercices;

import io.vertx.core.Vertx;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.unit.TestContext;
import io.vertx.ext.unit.junit.VertxUnitRunner;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.List;

@RunWith(VertxUnitRunner.class)
public class BrokerExercicesNatsTest {
	private Vertx vertx;
	private BrokerExercicesNats nats;
	/** Requests received by the fake broker module. */
	private final List<JsonObject> requests = new ArrayList<>();
	/** Raw NATS reply of the Exercices service, as the broker module returns it. */
	private Object reply;

	@Before
	public void setUp() {
		vertx = Vertx.vertx();
		reply = "{\"status\":\"ok\"}";
		vertx.eventBus().<JsonObject>consumer(BrokerExercicesNats.BROKER_REQUEST_ADDRESS, message -> {
			requests.add(message.body());
			message.reply(reply);
		});
		nats = new BrokerExercicesNats(vertx);
	}

	@After
	public void tearDown(final TestContext context) {
		vertx.close().onComplete(context.asyncAssertSuccess());
	}

	@Test
	public void sendsTheMessageAsAJsonStringWithItsTimeout(final TestContext context) {
		final JsonObject message = new JsonObject().put("uploadId", "u").put("index", 0).put("data", "AAEC");
		nats.request("exercices.archive.upload", message, 5000L).onComplete(context.asyncAssertSuccess(response -> {
			context.assertEquals(new JsonObject().put("status", "ok"), response);
			context.assertEquals(1, requests.size());
			context.assertEquals("exercices.archive.upload", requests.get(0).getString("subject"));
			context.assertEquals(5000L, requests.get(0).getLong("timeout"));
			context.assertEquals(message, new JsonObject(requests.get(0).getString("message")));
		}));
	}

	@Test
	public void rawRefusalOfTheServiceIsAReplyForTheCaller(final TestContext context) {
		// the serializer of the service sends raw JSON: a refusal is a reply, not a NATS failure
		reply = "{\"status\":\"rejected\",\"reason\":\"archive.request_invalid\"}";
		nats.request("exercices.archive.upload", new JsonObject(), 5000L).onComplete(context.asyncAssertSuccess(response ->
				context.assertEquals(new JsonObject().put("status", "rejected").put("reason", "archive.request_invalid"),
						response)));
	}

	@Test
	public void envelopeIsUnwrapped(final TestContext context) {
		reply = "{\"response\":{\"status\":\"ok\",\"activityId\":\"a\"},\"err\":null,\"disposed\":false,\"id\":null}";
		nats.request("exercices.archive.import", new JsonObject(), 5000L).onComplete(context.asyncAssertSuccess(response ->
				context.assertEquals(new JsonObject().put("status", "ok").put("activityId", "a"), response)));
	}

	@Test
	public void errorInTheEnvelopeFails(final TestContext context) {
		reply = "{\"response\":null,\"err\":{\"message\":\"invalid-request\"}}";
		nats.request("exercices.archive.export", new JsonObject(), 5000L).onComplete(context.asyncAssertFailure(e -> {
			context.assertFalse(e instanceof ExercicesUnavailableException);
			context.assertTrue(e.getMessage().contains("invalid-request"));
		}));
	}

	@Test
	public void emptyReplyFails(final TestContext context) {
		reply = "";
		nats.request("exercices.archive.export", new JsonObject(), 5000L).onComplete(context.asyncAssertFailure(e ->
				context.assertFalse(e instanceof ExercicesUnavailableException)));
	}

	@Test
	public void nullReplyFails(final TestContext context) {
		reply = null;
		nats.request("exercices.archive.export", new JsonObject(), 5000L).onComplete(context.asyncAssertFailure());
	}

	@Test
	public void invalidReplyFails(final TestContext context) {
		reply = "not json";
		nats.request("exercices.archive.export", new JsonObject(), 5000L).onComplete(context.asyncAssertFailure());
	}

	@Test
	public void brokerFailureMeansUnavailable(final TestContext context) {
		final Vertx other = Vertx.vertx();
		// The broker module fails the request when NATS has no responder or times out
		other.eventBus().<JsonObject>consumer(BrokerExercicesNats.BROKER_REQUEST_ADDRESS,
				message -> message.fail(500, "No responders available"));
		new BrokerExercicesNats(other).request("exercices.archive.export", new JsonObject(), 200L)
				.onComplete(context.asyncAssertFailure(e -> {
					context.assertTrue(e instanceof ExercicesUnavailableException);
					other.close();
				}));
	}

	private void assertBrokerFailure(final TestContext context, final String failure, final Class<?> expected) {
		final Vertx other = Vertx.vertx();
		other.eventBus().<JsonObject>consumer(BrokerExercicesNats.BROKER_REQUEST_ADDRESS,
				message -> message.fail(500, failure));
		new BrokerExercicesNats(other).request("exercices.archive.export", new JsonObject(), 200L)
				.onComplete(context.asyncAssertFailure(e -> {
					context.assertEquals(expected, e.getClass(), failure);
					other.close();
				}));
	}

	@Test
	public void natsTimeoutThroughTheBrokerIsATimeout(final TestContext context) {
		// a cancelled NATS request fails without message, or with the jnats timeout message
		assertBrokerFailure(context, null, ExercicesTimeoutException.class);
		assertBrokerFailure(context, "Future cancelled, response not registered in time, check connection status.",
				ExercicesTimeoutException.class);
		assertBrokerFailure(context, "java.util.concurrent.TimeoutException", ExercicesTimeoutException.class);
	}

	@Test
	public void otherBrokerErrorConcernsThisRequestOnly(final TestContext context) {
		assertBrokerFailure(context, "Subject cannot be empty", IllegalStateException.class);
	}

	@Test
	public void silentBrokerIsATimeout(final TestContext context) {
		final Vertx other = Vertx.vertx();
		other.eventBus().<JsonObject>consumer(BrokerExercicesNats.BROKER_REQUEST_ADDRESS, message -> {});
		new BrokerExercicesNats(other).request("exercices.archive.export", new JsonObject(), 100L)
				.onComplete(context.asyncAssertFailure(e -> {
					context.assertTrue(e instanceof ExercicesTimeoutException);
					other.close();
				}));
	}

	@Test
	public void missingBrokerMeansUnavailable(final TestContext context) {
		final Vertx other = Vertx.vertx();
		new BrokerExercicesNats(other).request("exercices.archive.export", new JsonObject(), 200L)
				.onComplete(context.asyncAssertFailure(e -> {
					context.assertTrue(e instanceof ExercicesUnavailableException);
					other.close();
				}));
	}
}
