package net.atos.entng.wiki.h5p;

import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import net.atos.entng.wiki.service.WikiServiceMongoImpl;
import org.entcore.common.user.UserInfos;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Rights on the H5P activities of a wiki page, all derived from the wiki shares: an activity
 * belongs to the page holding it, not to a user.
 * <ul>
 *   <li>{@code manage}: owner or manager of the wiki;</li>
 *   <li>{@code contrib}: manager or contributor of the wiki;</li>
 *   <li>{@code read}: manager, contributor or reader of the wiki.</li>
 * </ul>
 * A hidden page is only visible to managers and to its author (among the wiki readers), as in
 * the wiki itself: {@code read} and {@code contrib} are restricted the same way on it.
 * Everything is false for an unknown wiki or page.
 */
public final class H5PHostRights {

	private H5PHostRights() {
	}

	/**
	 * @param wiki    wiki document with {@code owner}, normalized {@code rights} and
	 *                {@code pages} ({@code _id}, {@code isVisible}, {@code author}); null if unknown
	 * @param pageId  page holding the activity, null for the wiki itself (page being created)
	 * @param userId  user to check
	 * @param groupIds groups of the user
	 */
	public static H5PRightsResponse compute(final JsonObject wiki, final String pageId,
											final String userId, final Collection<String> groupIds) {
		if (wiki == null || userId == null || userId.isEmpty()) {
			return H5PRightsResponse.NONE;
		}
		final JsonObject page;
		if (pageId == null || pageId.isEmpty()) {
			page = null;
		} else {
			page = findPage(wiki, pageId);
			if (page == null) {
				return H5PRightsResponse.NONE;
			}
		}
		final UserInfos user = new UserInfos();
		user.setUserId(userId);
		user.setGroupsIds(groupIds == null ? new ArrayList<>() : new ArrayList<>(groupIds));

		final boolean manage = WikiServiceMongoImpl.isManager(wiki, user);
		final boolean contrib = manage || WikiServiceMongoImpl.isContrib(wiki, user);
		final boolean read = contrib || WikiServiceMongoImpl.isRead(wiki, user);
		if (page != null && isHidden(page)) {
			final boolean seesPage = manage || (read && WikiServiceMongoImpl.isPageAuthor(page, userId));
			return new H5PRightsResponse(seesPage, contrib && seesPage, manage);
		}
		return new H5PRightsResponse(read, contrib, manage);
	}

	/**
	 * @param groupIdsByUser groups of each requested user (missing: no group)
	 * @return requested users who can read the page, in request order, without duplicates
	 */
	public static List<String> readers(final JsonObject wiki, final String pageId, final Collection<String> userIds,
									   final Map<String, ? extends Collection<String>> groupIdsByUser) {
		final Set<String> readers = new LinkedHashSet<>();
		if (wiki == null || userIds == null) {
			return new ArrayList<>(readers);
		}
		for (final String userId : userIds) {
			final Collection<String> groupIds = groupIdsByUser == null ? null : groupIdsByUser.get(userId);
			if (compute(wiki, pageId, userId, groupIds == null ? Collections.emptyList() : groupIds).isRead()) {
				readers.add(userId);
			}
		}
		return new ArrayList<>(readers);
	}

	/** Pages without visibility flag count as hidden, as in the wiki front and export. */
	static boolean isHidden(final JsonObject page) {
		return !Boolean.TRUE.equals(page.getValue("isVisible"));
	}

	private static JsonObject findPage(final JsonObject wiki, final String pageId) {
		final JsonArray pages = wiki.getJsonArray("pages");
		if (pages == null) {
			return null;
		}
		for (final Object page : pages) {
			if (page instanceof JsonObject && pageId.equals(((JsonObject) page).getValue("_id"))) {
				return (JsonObject) page;
			}
		}
		return null;
	}
}
