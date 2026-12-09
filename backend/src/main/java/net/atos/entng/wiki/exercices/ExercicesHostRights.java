package net.atos.entng.wiki.exercices;

import io.vertx.core.json.JsonObject;
import net.atos.entng.wiki.service.WikiServiceMongoImpl;
import org.entcore.common.user.UserInfos;

import java.util.ArrayList;
import java.util.Collection;

/**
 * Rights on the exercises of a wiki, all derived from the wiki shares, as for an attachment:
 * an exercise belongs to the wiki hosting it, not to a user nor to a page (an exercise moved
 * from one page to another keeps its id and its rights).
 * <ul>
 *   <li>{@code manage}: owner or manager of the wiki;</li>
 *   <li>{@code contrib}: manager or contributor of the wiki;</li>
 *   <li>{@code read}: manager, contributor or reader of the wiki.</li>
 * </ul>
 * The title of the wiki is given as {@code name} to a user who can read it only: a user without
 * any share does not learn it. Everything is false, and no name, for an unknown wiki.
 */
public final class ExercicesHostRights {

	private ExercicesHostRights() {
	}

	/**
	 * @param wiki     wiki document with {@code owner}, {@code title} and normalized {@code rights};
	 *                 null if unknown
	 * @param userId   user to check
	 * @param groupIds groups of the user
	 */
	public static ExercicesRightsResponse compute(final JsonObject wiki, final String userId,
												  final Collection<String> groupIds) {
		if (wiki == null || userId == null || userId.trim().isEmpty()) {
			return ExercicesRightsResponse.NONE;
		}
		final UserInfos user = new UserInfos();
		user.setUserId(userId);
		user.setGroupsIds(groupIds == null ? new ArrayList<>() : new ArrayList<>(groupIds));

		final boolean manage = WikiServiceMongoImpl.isManager(wiki, user);
		final boolean contrib = manage || WikiServiceMongoImpl.isContrib(wiki, user);
		final boolean read = contrib || WikiServiceMongoImpl.isRead(wiki, user);
		return new ExercicesRightsResponse(read, contrib, manage, read ? title(wiki) : null);
	}

	/** Title of the wiki, null if missing or blank. */
	private static String title(final JsonObject wiki) {
		final Object title = wiki.getValue("title");
		return title instanceof String && !((String) title).trim().isEmpty() ? (String) title : null;
	}
}
