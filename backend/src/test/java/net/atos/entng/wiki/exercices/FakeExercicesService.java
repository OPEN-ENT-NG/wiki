package net.atos.entng.wiki.exercices;

import io.vertx.core.Future;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.json.JsonObject;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * The Exercices service as seen through NATS, in memory: exercises hosted by wikis, the
 * archive and copy subjects of the contract, and the requests received.
 */
class FakeExercicesService implements ExercicesNats {
	/** Package by exercise. */
	final Map<String, Buffer> packages = new HashMap<>();
	/** Host wiki by exercise. */
	final Map<String, String> hosts = new HashMap<>();
	/** Requests received: subject and message. */
	final List<JsonObject> requests = new ArrayList<>();
	/** Uploaded chunks by upload id, by index. */
	final Map<String, Map<Integer, Buffer>> uploads = new HashMap<>();
	/** Packages (by content) the import rejects. */
	final Set<String> rejected = new HashSet<>();
	/** Every request fails as if NATS had no responder. */
	boolean unavailable;
	/** Requests on these subjects get no reply in time. */
	final Set<String> timeouts = new HashSet<>();
	/** Called on each export request, before the reply (to change a package meanwhile). */
	Runnable onExport = () -> {};
	/** Reply to the copy of these exercises instead of a copy (refusal, error…). */
	final Map<String, JsonObject> copyReplies = new HashMap<>();

	static Buffer packageOf(final String content, final int size) {
		final Buffer pkg = Buffer.buffer(size);
		pkg.appendBytes(new byte[]{'P', 'K', 3, 4});
		final byte[] text = content.getBytes();
		while (pkg.length() < size) {
			pkg.appendByte(text[pkg.length() % text.length]);
		}
		return pkg;
	}

	static String sha256(final Buffer data) {
		try {
			final StringBuilder hex = new StringBuilder();
			for (final byte b : MessageDigest.getInstance("SHA-256").digest(data.getBytes())) {
				hex.append(String.format("%02x", b));
			}
			return hex.toString();
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	void host(final String activityId, final String wikiId, final Buffer pkg) {
		packages.put(activityId, pkg);
		hosts.put(activityId, wikiId);
	}

	List<JsonObject> requests(final String subject) {
		final List<JsonObject> result = new ArrayList<>();
		for (final JsonObject request : requests) {
			if (subject.equals(request.getString("subject"))) {
				result.add(request.getJsonObject("message"));
			}
		}
		return result;
	}

	@Override
	public Future<JsonObject> request(final String subject, final JsonObject message, final long timeout) {
		requests.add(new JsonObject().put("subject", subject).put("message", message.copy()).put("timeout", timeout));
		if (unavailable) {
			return Future.failedFuture(new ExercicesUnavailableException(subject + ": no answer", null));
		}
		if (timeouts.contains(subject)) {
			return Future.failedFuture(new ExercicesTimeoutException(subject + ": no reply in time", null));
		}
		switch (subject) {
			case ExercicesArchiveClient.EXPORT_SUBJECT:
				return Future.succeededFuture(export(message));
			case ExercicesArchiveClient.UPLOAD_SUBJECT:
				uploads.computeIfAbsent(message.getString("uploadId"), k -> new TreeMap<>())
						.put(message.getInteger("index"), Buffer.buffer(Base64.getDecoder().decode(message.getString("data"))));
				return Future.succeededFuture(new JsonObject().put("status", "ok"));
			case ExercicesArchiveClient.IMPORT_SUBJECT:
				return Future.succeededFuture(importPackage(message));
			case ExercicesPageCopier.COPY_SUBJECT:
				return Future.succeededFuture(copy(message));
			default:
				return Future.failedFuture(new IllegalStateException("unknown subject " + subject));
		}
	}

	private JsonObject export(final JsonObject message) {
		onExport.run();
		final String activityId = message.getString("activityId");
		final Buffer pkg = packages.get(activityId);
		if (pkg == null || !"wiki".equals(message.getString("application"))
				|| !message.getString("resourceId").equals(hosts.get(activityId))) {
			return new JsonObject().put("status", "not-found");
		}
		final int offset = message.getInteger("offset");
		if (offset < 0 || offset > pkg.length()) {
			return new JsonObject().put("status", "rejected").put("reason", "archive.offset_invalid");
		}
		final int end = Math.min(pkg.length(), offset + ExercicesArchiveClient.CHUNK_SIZE);
		return new JsonObject()
				.put("status", "ok")
				.put("title", "Exercise " + activityId)
				.put("size", pkg.length())
				.put("sha256", sha256(pkg))
				.put("offset", offset)
				.put("data", Base64.getEncoder().encodeToString(pkg.getBytes(offset, end)));
	}

	/** A new exercise hosted by the target wiki, with the package of the original. */
	private JsonObject copy(final JsonObject message) {
		final String activityId = message.getString("activityId");
		if (copyReplies.containsKey(activityId)) {
			return copyReplies.get(activityId);
		}
		if (!"wiki".equals(message.getString("application"))) {
			return new JsonObject().put("status", "rejected").put("reason", "copy.request_invalid");
		}
		if (!packages.containsKey(activityId)) {
			return new JsonObject().put("status", "not-found");
		}
		final String newId = UUID.randomUUID().toString();
		host(newId, message.getString("resourceId"), packages.get(activityId));
		return new JsonObject().put("status", "ok").put("activityId", newId);
	}

	private JsonObject importPackage(final JsonObject message) {
		if (!"wiki".equals(message.getString("application"))) {
			return new JsonObject().put("status", "rejected").put("reason", "archive.request_invalid");
		}
		final Map<Integer, Buffer> chunks = uploads.remove(message.getString("uploadId"));
		final Buffer pkg = Buffer.buffer();
		if (chunks != null) {
			chunks.values().forEach(pkg::appendBuffer);
		}
		if (chunks == null || chunks.size() != message.getInteger("chunks")
				|| pkg.length() != message.getInteger("size")
				|| !sha256(pkg).equals(message.getString("sha256"))) {
			return new JsonObject().put("status", "rejected").put("reason", "upload-mismatch");
		}
		if (rejected.contains(pkg.toString())) {
			return new JsonObject().put("status", "rejected").put("reason", "library-not-installed");
		}
		final String activityId = UUID.randomUUID().toString();
		host(activityId, message.getString("resourceId"), pkg);
		return new JsonObject().put("status", "ok").put("activityId", activityId);
	}
}
