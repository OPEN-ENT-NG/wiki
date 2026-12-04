package net.atos.entng.wiki.exercices;

import io.vertx.core.Future;
import io.vertx.core.Promise;
import io.vertx.core.Vertx;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.file.AsyncFile;
import io.vertx.core.file.FileSystem;
import io.vertx.core.file.OpenOptions;
import io.vertx.core.json.JsonObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;

/**
 * Packages ({@code .h5p}) of exercises, to and from the Exercices service, for the archives
 * of the wiki (export, import, duplication).
 * <p>
 * NATS refuses messages over 1 MiB: a package travels in chunks of {@value #CHUNK_SIZE} raw
 * bytes at most, base64 in the JSON.
 * </p>
 * <ul>
 *   <li>{@code exercices.archive.export}: {@code {activityId, application, resourceId, offset}},
 *   reply {@code {status: "ok", title, size, sha256, offset, data}} or
 *   {@code {status: "not-found"}};</li>
 *   <li>{@code exercices.archive.upload}: {@code {uploadId, index, data}}, reply
 *   {@code {status: "ok"}};</li>
 *   <li>{@code exercices.archive.import}: {@code {uploadId, chunks, size, sha256, userId,
 *   application, resourceId}}, reply {@code {status: "ok", activityId}} or
 *   {@code {status: "rejected", reason}}.</li>
 * </ul>
 * On the three subjects, {@code {status: "rejected", reason}} (invalid request, chunk over the
 * limit, refused package…) and {@code {status: "error"}} (failure of the service) only fail
 * the exercise concerned. Ids and hashes are compared in lower case.
 * The import is idempotent by upload: a full import queue ({@code archive.busy}) is asked
 * again after 2, 5 then 10 seconds, and an import without reply in time once more, with the
 * same upload and without sending its chunks again, as long as the deadline allows.
 * A package is never held in memory beyond its size limit: the export writes each chunk to
 * the file as it comes, the import checks the size of the file before reading it.
 */
public class ExercicesArchiveClient {
	public static final String EXPORT_SUBJECT = "exercices.archive.export";
	public static final String UPLOAD_SUBJECT = "exercices.archive.upload";
	public static final String IMPORT_SUBJECT = "exercices.archive.import";
	public static final String APPLICATION = "wiki";
	/** Raw bytes per message at most: 256 KiB, about 342 KiB in base64. */
	public static final int CHUNK_SIZE = 256 * 1024;

	private static final String STATUS_OK = "ok";
	private static final String STATUS_NOT_FOUND = "not-found";
	private static final Pattern SHA256 = Pattern.compile("^[0-9a-f]{64}$");
	/** Waits before asking again an import refused with {@code archive.busy}. */
	static final long[] BUSY_DELAYS = {2000L, 5000L, 10000L};
	private static final String REASON_BUSY = "archive.busy";

	private final ExercicesNats nats;
	private final FileSystem fs;
	private final Function<Long, Future<Void>> sleep;
	private final LongSupplier clock;
	private final long[] busyDelays;
	private final long timeout;
	private final long importTimeout;
	private final long maxSize;

	/**
	 * @param vertx         its file system holds the packages (written on export, read on
	 *                      import), its timers space the imports asked again
	 * @param timeout       milliseconds to wait for a chunk (export or upload)
	 * @param importTimeout milliseconds to wait for the import of an uploaded package
	 * @param maxSize       largest package accepted, in bytes, either way
	 */
	public ExercicesArchiveClient(final ExercicesNats nats, final Vertx vertx, final long timeout,
								  final long importTimeout, final long maxSize) {
		this(nats, vertx.fileSystem(), delay -> {
			final Promise<Void> waited = Promise.promise();
			vertx.setTimer(delay, id -> waited.complete());
			return waited.future();
		}, System::currentTimeMillis, BUSY_DELAYS, timeout, importTimeout, maxSize);
	}

	ExercicesArchiveClient(final ExercicesNats nats, final FileSystem fs, final Function<Long, Future<Void>> sleep,
						   final LongSupplier clock, final long[] busyDelays, final long timeout,
						   final long importTimeout, final long maxSize) {
		this.nats = nats;
		this.fs = fs;
		this.sleep = sleep;
		this.clock = clock;
		this.busyDelays = busyDelays;
		this.timeout = timeout;
		this.importTimeout = importTimeout;
		this.maxSize = maxSize;
	}

	/**
	 * Writes the package of an exercise hosted by a wiki to a new file, chunk after chunk. When
	 * the package changes during the download (exercise modified), the download starts again
	 * once. The file is never left incomplete: it is deleted on any failure.
	 *
	 * @param path file to create; an existing file is never replaced
	 * @return true when written, false when the service does not know the exercise as hosted by
	 * this wiki (unknown, deleted, or hosted elsewhere: nothing written); fails when the service
	 * does not answer, the package is invalid, empty or too large, keeps changing, or the
	 * exercise disappears during the download
	 */
	public Future<Boolean> exportPackage(final String activityId, final String wikiId, final String path) {
		return download(activityId, wikiId, path).recover(e -> e instanceof PackageChangedException
				? download(activityId, wikiId, path)
				: Future.failedFuture(e));
	}

	/**
	 * Creates a new exercise hosted by a wiki from a package file of an archive: checks the
	 * file (regular, not a link, not empty, not too large, a ZIP archive), uploads its chunks,
	 * then asks for the import on behalf of the importer.
	 *
	 * @return the id of the new exercise; fails when the file is refused, the service rejects
	 * the package or does not answer
	 */
	public Future<String> importPackageFile(final String path, final String wikiId, final String userId,
											final long deadline) {
		return fs.lprops(path).compose(props -> {
			if (!props.isRegularFile() || props.isSymbolicLink()) {
				return Future.<Buffer>failedFuture(new IllegalStateException("not a regular file"));
			}
			if (props.size() <= 0 || props.size() > maxSize) {
				return Future.<Buffer>failedFuture(new IllegalStateException("package of " + props.size() + " bytes"));
			}
			return fs.readFile(path);
		}).compose(pkg -> ExercicesArchiveFiles.isZip(pkg)
				? importPackage(pkg, wikiId, userId, deadline)
				: Future.failedFuture(new IllegalStateException("not a package")));
	}

	/**
	 * Creates a new exercise hosted by a wiki from a package: uploads its chunks, then asks for
	 * the import on behalf of the importer.
	 *
	 * @return the id of the new exercise; fails when the service rejects the package or does
	 * not answer
	 */
	public Future<String> importPackage(final Buffer pkg, final String wikiId, final String userId) {
		return importPackage(pkg, wikiId, userId, Long.MAX_VALUE);
	}

	/**
	 * @param deadline time (of the clock) after which an import is no longer asked again
	 */
	public Future<String> importPackage(final Buffer pkg, final String wikiId, final String userId,
										final long deadline) {
		if (pkg == null || pkg.length() == 0) {
			return Future.failedFuture(new IllegalStateException("empty package"));
		}
		if (pkg.length() > maxSize) {
			return Future.failedFuture(new IllegalStateException("package over " + maxSize + " bytes"));
		}
		final String uploadId = UUID.randomUUID().toString();
		final int chunks = (pkg.length() + CHUNK_SIZE - 1) / CHUNK_SIZE;
		// hashed chunk by chunk, so that a large package does not hold the event loop at once
		final MessageDigest digest = newDigest();
		return upload(uploadId, pkg, 0, chunks, digest)
				.compose(v -> requestImport(new JsonObject()
						.put("uploadId", uploadId)
						.put("chunks", chunks)
						.put("size", pkg.length())
						.put("sha256", hex(digest.digest()))
						.put("userId", userId)
						.put("application", APPLICATION)
						.put("resourceId", wikiId), deadline, 0, false));
	}

	/**
	 * Asks for the import of an uploaded package. The service keeps the chunks and answers the
	 * same for the same upload: a full queue is asked again after a growing delay, a missing
	 * reply once, within the deadline.
	 *
	 * @param busy     times the queue was full so far
	 * @param timedOut whether one request already got no reply in time
	 */
	private Future<String> requestImport(final JsonObject request, final long deadline, final int busy,
										 final boolean timedOut) {
		return nats.request(IMPORT_SUBJECT, request, importTimeout).transform(ar -> {
			if (ar.failed()) {
				return ar.cause() instanceof ExercicesTimeoutException && !timedOut && clock.getAsLong() < deadline
						? requestImport(request, deadline, busy, true)
						: Future.failedFuture(ar.cause());
			}
			final JsonObject reply = ar.result();
			final String activityId = reply.getString("activityId");
			if (STATUS_OK.equals(reply.getString("status")) && ExercicesActivityIds.isActivityId(activityId)) {
				return Future.succeededFuture(activityId.toLowerCase(Locale.ROOT));
			}
			if (REASON_BUSY.equals(reply.getString("reason")) && busy < busyDelays.length
					&& clock.getAsLong() + busyDelays[busy] <= deadline) {
				return sleep.apply(busyDelays[busy]).compose(v -> requestImport(request, deadline, busy + 1, timedOut));
			}
			return Future.failedFuture(refused(IMPORT_SUBJECT, reply));
		});
	}

	private Future<Void> upload(final String uploadId, final Buffer pkg, final int index, final int chunks,
								final MessageDigest digest) {
		if (index >= chunks) {
			return Future.succeededFuture();
		}
		final int start = index * CHUNK_SIZE;
		final byte[] data = pkg.getBytes(start, Math.min(pkg.length(), start + CHUNK_SIZE));
		digest.update(data);
		final JsonObject request = new JsonObject()
				.put("uploadId", uploadId)
				.put("index", index)
				.put("data", Base64.getEncoder().encodeToString(data));
		return chunkRequest(UPLOAD_SUBJECT, request).compose(reply -> STATUS_OK.equals(reply.getString("status"))
				? upload(uploadId, pkg, index + 1, chunks, digest)
				: Future.failedFuture(refused(UPLOAD_SUBJECT + " (chunk " + index + ")", reply)));
	}

	private Future<Boolean> download(final String activityId, final String wikiId, final String path) {
		return fetch(activityId, wikiId, 0).compose(first -> {
			if (first == null) {
				return Future.succeededFuture(false);
			}
			if (first.size <= 0 || first.size > maxSize) {
				return Future.failedFuture(new IllegalStateException("package of " + first.size + " bytes"));
			}
			// createNew: never replaces a file, a wiki document could have the same name
			return fs.open(path, new OpenOptions().setCreateNew(true).setWrite(true)).compose(file ->
					new Download(activityId, wikiId, first, file).next(first)
							.compose(v -> file.close())
							.recover(e -> file.close().recover(closed -> Future.succeededFuture())
									.compose(closed -> fs.delete(path).recover(deleted -> Future.succeededFuture()))
									.compose(deleted -> Future.<Void>failedFuture(e)))
							.map(true));
		});
	}

	/** One download to a file: its chunks are checked, hashed and written in order. */
	private final class Download {
		private final String activityId;
		private final String wikiId;
		private final Chunk header;
		private final AsyncFile file;
		private final MessageDigest digest = newDigest();
		private long written;

		Download(final String activityId, final String wikiId, final Chunk header, final AsyncFile file) {
			this.activityId = activityId;
			this.wikiId = wikiId;
			this.header = header;
			this.file = file;
		}

		Future<Void> next(final Chunk chunk) {
			if (chunk == null) {
				return Future.failedFuture(new IllegalStateException("exercise gone during the download"));
			}
			if (chunk.size != header.size || !chunk.sha256.equals(header.sha256)) {
				return Future.failedFuture(new PackageChangedException());
			}
			if (chunk.offset != written || chunk.data.length > CHUNK_SIZE || chunk.data.length == 0
					|| written + chunk.data.length > header.size) {
				return Future.failedFuture(new IllegalStateException("invalid chunk at offset " + chunk.offset));
			}
			digest.update(chunk.data);
			written += chunk.data.length;
			return file.write(Buffer.buffer(chunk.data)).compose(v -> {
				if (written < header.size) {
					return fetch(activityId, wikiId, written).compose(this::next);
				}
				return hex(digest.digest()).equals(header.sha256)
						? Future.succeededFuture()
						: Future.failedFuture(new PackageChangedException());
			});
		}
	}

	/** One chunk; null when the exercise is not found. */
	private Future<Chunk> fetch(final String activityId, final String wikiId, final long offset) {
		final JsonObject request = new JsonObject()
				.put("activityId", activityId)
				.put("application", APPLICATION)
				.put("resourceId", wikiId)
				.put("offset", offset);
		return chunkRequest(EXPORT_SUBJECT, request).compose(reply -> {
			final String status = reply.getString("status");
			if (STATUS_NOT_FOUND.equals(status)) {
				return Future.succeededFuture(null);
			}
			if (!STATUS_OK.equals(status)) {
				return Future.failedFuture(refused(EXPORT_SUBJECT + " (offset " + offset + ")", reply));
			}
			try {
				return Future.succeededFuture(new Chunk(reply));
			} catch (RuntimeException e) {
				return Future.failedFuture(new IllegalStateException("invalid export reply at offset " + offset));
			}
		});
	}

	/**
	 * A reply other than {@code ok}: {@code rejected} with its reason, {@code error}, or
	 * anything unexpected. It only fails the exercise concerned.
	 */
	private static IllegalStateException refused(final String subject, final JsonObject reply) {
		final String status = reply.getString("status");
		final String reason = reply.getString("reason");
		return new IllegalStateException(subject + ": " + status + (reason == null ? "" : " " + reason));
	}

	/**
	 * A chunk is small and quick to serve: when one gets no reply in time, the service is
	 * taken for unavailable and the next exercises are not asked for. An import may be long:
	 * its timeout only fails that exercise.
	 */
	private Future<JsonObject> chunkRequest(final String subject, final JsonObject request) {
		return nats.request(subject, request, timeout).recover(e -> Future.failedFuture(
				e instanceof ExercicesTimeoutException ? new ExercicesUnavailableException(e.getMessage(), e) : e));
	}

	private static MessageDigest newDigest() {
		try {
			return MessageDigest.getInstance("SHA-256");
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	private static String hex(final byte[] digest) {
		final StringBuilder hex = new StringBuilder(digest.length * 2);
		for (final byte b : digest) {
			hex.append(Character.forDigit((b >> 4) & 0xf, 16)).append(Character.forDigit(b & 0xf, 16));
		}
		return hex.toString();
	}

	/** A chunk of {@code exercices.archive.export}; throws when a field is missing or invalid. */
	private static final class Chunk {
		final long size;
		final String sha256;
		final long offset;
		final byte[] data;

		Chunk(final JsonObject reply) {
			this.size = reply.getLong("size");
			this.sha256 = reply.getString("sha256").toLowerCase(Locale.ROOT);
			this.offset = reply.getLong("offset");
			this.data = Base64.getDecoder().decode(reply.getString("data", "").getBytes(StandardCharsets.US_ASCII));
			if (!SHA256.matcher(sha256).matches()) {
				throw new IllegalArgumentException("invalid sha256");
			}
		}
	}

	/** The package changed during its download: the exercise was modified meanwhile. */
	static final class PackageChangedException extends RuntimeException {
		PackageChangedException() {
			super("package changed during the download", null, false, false);
		}
	}
}
