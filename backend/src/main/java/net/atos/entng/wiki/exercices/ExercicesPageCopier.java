package net.atos.entng.wiki.exercices;

import io.vertx.core.Future;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.core.logging.Logger;
import io.vertx.core.logging.LoggerFactory;
import org.entcore.common.user.UserInfos;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * New exercises for the pages of a wiki duplicated to other wikis (or the same one): each
 * exercise embedded in the copied pages becomes a new exercise hosted by each target wiki, so
 * that the copies do not share the results of the original.
 * <p>
 * {@code exercices.activity.copy}, one request per exercise and target wiki, one after the
 * other:
 * {@code {activityId, userId, groupIds, application, resourceId, sourceResourceId, profile}}
 * where {@code resourceId} is the target wiki, {@code sourceResourceId} the wiki the pages are
 * duplicated from, the user the one who duplicates and {@code profile} the profile of their
 * session ({@code Teacher}, {@code Student}..., left out when the session has none). The
 * Exercices service checks, by asking the wiki ({@code wiki.exercices.rights}), that this user
 * can read the exercise and can contribute to the target wiki; a user who is neither a teacher
 * nor a member of staff must also contribute to the wiki the exercise belongs to, since the
 * copy opens its answers to them (rule 7 of the Exercices service, 11/12/2026). An exercise
 * attached to the source wiki (it belongs to another wiki) is read there and copied in the
 * version that wiki shows; any other is read on the wiki it belongs to. Replies:
 * </p>
 * <ul>
 *   <li>{@code {status: "ok", activityId}}: the new exercise, its id replaces the old one;</li>
 *   <li>{@code {status: "not-found"}}: unknown, deleted, or its host is not readable by the
 *   user: the block keeps its id (it shows as unavailable, as before the duplication);</li>
 *   <li>{@code {status: "rejected", reason: "copy.forbidden"}}: the user cannot contribute to
 *   the target wiki: the copy fails with {@link #ERROR_FORBIDDEN};</li>
 *   <li>{@code {status: "rejected", reason: "activity.copy_forbidden"}}: the user reads the
 *   exercise but, being neither a teacher nor a member of staff, does not contribute to the
 *   wiki it belongs to: the copy fails with {@link #ERROR_SOURCE_FORBIDDEN};</li>
 *   <li>any other reply ({@code rejected} with another reason, {@code error}, an unknown
 *   status), no reply in time or nobody to answer: the copy fails with
 *   {@link #ERROR_UNAVAILABLE}. The old id is never kept silently in that case: the copy
 *   would share the exercise again.</li>
 * </ul>
 * The number of copies of one duplication (distinct exercises times target wikis) is capped:
 * over it, nothing is copied ({@link #ERROR_TOO_MANY}). The first failure stops the copies,
 * for every target wiki: the exercises copied before it stay in the Exercices service without
 * any page (as when a block is removed from a page), until a management screen can clean them
 * up. Failures are logged without user id.
 */
public class ExercicesPageCopier {
	private static final Logger log = LoggerFactory.getLogger(ExercicesPageCopier.class);

	public static final String COPY_SUBJECT = "exercices.activity.copy";
	public static final String APPLICATION = "wiki";
	/** The user cannot contribute to the target wiki. */
	public static final String ERROR_FORBIDDEN = "wiki.page.duplicate.exercices.forbidden";
	/**
	 * The user only reads the wiki an exercise belongs to and is neither a teacher nor a member
	 * of staff: copying it would give them its answers.
	 */
	public static final String ERROR_SOURCE_FORBIDDEN = "wiki.page.duplicate.exercices.source.forbidden";
	/** The Exercices service refused or failed a copy, or did not answer. */
	public static final String ERROR_UNAVAILABLE = "wiki.page.duplicate.exercices.unavailable";
	/** More copies of exercises for one duplication than the limit. */
	public static final String ERROR_TOO_MANY = "wiki.page.duplicate.exercices.too.many";

	private static final String STATUS_OK = "ok";
	private static final String STATUS_NOT_FOUND = "not-found";
	private static final String STATUS_REJECTED = "rejected";
	private static final String REASON_FORBIDDEN = "copy.forbidden";
	private static final String REASON_SOURCE_FORBIDDEN = "activity.copy_forbidden";

	private final ExercicesNats nats;
	private final long timeout;
	private final int maxCopies;

	/**
	 * @param timeout   milliseconds to wait for the reply to one copy
	 * @param maxCopies most copies for one duplication: distinct exercises times target wikis;
	 *                  over it, nothing is copied and the duplication fails
	 */
	public ExercicesPageCopier(final ExercicesNats nats, final long timeout, final int maxCopies) {
		this.nats = nats;
		this.timeout = timeout;
		this.maxCopies = maxCopies;
	}

	/**
	 * Copies the exercises of pages about to be added to wikis, one wiki after the other, then,
	 * once every copy is made, replaces their ids in the pages of each wiki ({@code content}
	 * and {@code jsonContent}). Pages without exercise cost no request.
	 *
	 * @param sourceWikiId      wiki the pages are duplicated from
	 * @param pagesByTargetWiki copies of pages by wiki that receives them (and hosts the new
	 *                          exercises), modified in place
	 * @return fails with one of the error keys of this class, every page then unchanged
	 */
	public Future<Void> copyInPages(final UserInfos user, final String sourceWikiId,
									final Map<String, JsonArray> pagesByTargetWiki) {
		final Map<String, List<String>> idsByTargetWiki = new LinkedHashMap<>();
		int copies = 0;
		for (final Map.Entry<String, JsonArray> target : pagesByTargetWiki.entrySet()) {
			final List<String> activityIds = ExercicesActivityIds.fromPages(target.getValue());
			if (!activityIds.isEmpty()) {
				idsByTargetWiki.put(target.getKey(), activityIds);
				copies += activityIds.size();
			}
		}
		if (copies > maxCopies) {
			log.warn("Exercises of a duplicated page not copied: " + copies + " copies for "
					+ idsByTargetWiki.size() + " wikis, over the limit of " + maxCopies);
			return Future.failedFuture(ERROR_TOO_MANY);
		}
		final Map<String, Map<String, String>> newIdsByTargetWiki = new LinkedHashMap<>();
		Future<Void> chain = Future.succeededFuture();
		for (final Map.Entry<String, List<String>> target : idsByTargetWiki.entrySet()) {
			chain = chain.compose(v -> copy(user, sourceWikiId, target.getValue(), target.getKey()).map(newIds -> {
				newIdsByTargetWiki.put(target.getKey(), newIds);
				return (Void) null;
			}));
		}
		return chain.map(v -> {
			for (final Map.Entry<String, Map<String, String>> target : newIdsByTargetWiki.entrySet()) {
				for (final Object page : pagesByTargetWiki.get(target.getKey())) {
					if (page instanceof JsonObject) {
						ExercicesActivityIds.replaceInPage((JsonObject) page, target.getValue());
					}
				}
			}
			return null;
		});
	}

	/**
	 * Copies exercises to a wiki on behalf of a user, one request after the other.
	 *
	 * @param sourceWikiId wiki the exercises are copied from, null when unknown: the service
	 *                     then reads them on the wiki they belong to
	 * @param activityIds  ids of the exercises; duplicates and invalid ids are ignored
	 * @param targetWikiId wiki that hosts the new exercises
	 * @return new id by old id, both lower case, without the exercises not found; fails with
	 * {@link #ERROR_TOO_MANY} (more exercises than the limit, no request sent),
	 * {@link #ERROR_FORBIDDEN}, {@link #ERROR_SOURCE_FORBIDDEN} or
	 * {@link #ERROR_UNAVAILABLE}
	 */
	public Future<Map<String, String>> copy(final UserInfos user, final String sourceWikiId,
											 final List<String> activityIds, final String targetWikiId) {
		final Set<String> ids = new LinkedHashSet<>();
		if (activityIds != null) {
			for (final String activityId : activityIds) {
				if (ExercicesActivityIds.isActivityId(activityId)) {
					ids.add(activityId.toLowerCase(Locale.ROOT));
				}
			}
		}
		if (ids.isEmpty()) {
			return Future.succeededFuture(Collections.emptyMap());
		}
		if (ids.size() > maxCopies) {
			log.warn("Exercises of a duplicated page not copied to wiki " + targetWikiId + ": " + ids.size()
					+ " exercises, over the limit of " + maxCopies);
			return Future.failedFuture(ERROR_TOO_MANY);
		}
		final JsonArray groupIds = user.getGroupsIds() == null ? new JsonArray() : new JsonArray(user.getGroupsIds());
		// Profile of the session: the service trusts it over the one it last saw for this user.
		final String profile = user.getType() == null || user.getType().trim().isEmpty() ? null : user.getType();
		final Map<String, String> newIds = new LinkedHashMap<>();
		Future<Void> chain = Future.succeededFuture();
		for (final String activityId : ids) {
			final JsonObject request = new JsonObject()
					.put("activityId", activityId)
					.put("userId", user.getUserId())
					.put("groupIds", groupIds.copy())
					.put("application", APPLICATION)
					.put("resourceId", targetWikiId);
			if (sourceWikiId != null) {
				request.put("sourceResourceId", sourceWikiId);
			}
			if (profile != null) {
				request.put("profile", profile);
			}
			chain = chain.compose(v -> copyOne(request, targetWikiId, newIds));
		}
		return chain.map(v -> newIds);
	}

	private Future<Void> copyOne(final JsonObject request, final String targetWikiId, final Map<String, String> newIds) {
		final String activityId = request.getString("activityId");
		return nats.request(COPY_SUBJECT, request, timeout).transform(ar -> {
			if (ar.failed()) {
				final Throwable e = ar.cause();
				log.error("Exercise " + activityId + " not copied to wiki " + targetWikiId + ": "
						+ e.getClass().getSimpleName() + " " + e.getMessage());
				return Future.failedFuture(ERROR_UNAVAILABLE);
			}
			final JsonObject reply = ar.result();
			final String status = string(reply, "status");
			final String newId = string(reply, "activityId");
			if (STATUS_OK.equals(status) && ExercicesActivityIds.isActivityId(newId)) {
				newIds.put(activityId, newId.toLowerCase(Locale.ROOT));
				return Future.succeededFuture();
			}
			if (STATUS_NOT_FOUND.equals(status)) {
				// unknown, deleted, or hosted by a wiki the user cannot read: the block keeps its id
				log.info("Exercise " + activityId + " not copied to wiki " + targetWikiId + ": not found");
				return Future.succeededFuture();
			}
			final String reason = string(reply, "reason");
			log.warn("Exercise " + activityId + " not copied to wiki " + targetWikiId + ": " + status
					+ (reason == null ? "" : " " + reason));
			if (STATUS_REJECTED.equals(status) && REASON_FORBIDDEN.equals(reason)) {
				return Future.failedFuture(ERROR_FORBIDDEN);
			}
			if (STATUS_REJECTED.equals(status) && REASON_SOURCE_FORBIDDEN.equals(reason)) {
				return Future.failedFuture(ERROR_SOURCE_FORBIDDEN);
			}
			return Future.failedFuture(ERROR_UNAVAILABLE);
		});
	}

	/** A string field of a reply, null when missing or of another type. */
	private static String string(final JsonObject reply, final String field) {
		final Object value = reply == null ? null : reply.getValue(field);
		return value instanceof String ? (String) value : null;
	}
}
