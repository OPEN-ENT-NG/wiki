package net.atos.entng.wiki.exercices;

import io.vertx.core.Future;

/** Answers the Exercices service about rights on the exercises of a wiki ({@code wiki.exercices.rights}). */
public class ExercicesHostService {
	private final ExercicesHostStore store;

	public ExercicesHostService(final ExercicesHostStore store) {
		this.store = store;
	}

	/** One read of the wiki; everything false for an unknown wiki. */
	public Future<ExercicesRightsResponse> rights(final ExercicesRightsRequest request) {
		if (request == null || isBlank(request.getResourceId()) || isBlank(request.getUserId())) {
			return Future.succeededFuture(ExercicesRightsResponse.NONE);
		}
		return store.findWiki(request.getResourceId()).map(wiki -> wiki
				.map(w -> ExercicesHostRights.compute(w, request.getUserId(), request.getGroupIds()))
				.orElse(ExercicesRightsResponse.NONE));
	}

	private static boolean isBlank(final String value) {
		return value == null || value.trim().isEmpty();
	}
}
