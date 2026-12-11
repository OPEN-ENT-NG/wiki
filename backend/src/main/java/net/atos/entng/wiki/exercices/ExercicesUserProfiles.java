package net.atos.entng.wiki.exercices;

import io.vertx.core.Future;
import io.vertx.core.Promise;
import io.vertx.core.eventbus.EventBus;
import org.entcore.common.user.UserUtils;

import java.util.Optional;

/**
 * Profile of a user ({@code Teacher}, {@code Personnel}, {@code Student}, {@code Relative}...),
 * for the operations on exercises made without their request at hand (archive export).
 */
@FunctionalInterface
public interface ExercicesUserProfiles {

	/**
	 * @return the profile, empty when unknown; never failed: an unknown profile is treated as
	 * the most restricted one
	 */
	Future<Optional<String>> profileOf(String userId);

	/**
	 * The profile of the session of the user, created for the occasion when they are
	 * disconnected ({@code findByUserId}, {@code allowDisconnectedUser}); empty when the session
	 * manager does not find the user or does not answer in time.
	 */
	static ExercicesUserProfiles fromSessions(final EventBus eb) {
		return userId -> {
			final Promise<Optional<String>> promise = Promise.promise();
			UserUtils.getUserInfos(eb, userId, user -> promise.complete(
					Optional.ofNullable(user == null ? null : user.getType())
							.filter(type -> !type.trim().isEmpty())));
			return promise.future();
		};
	}
}
