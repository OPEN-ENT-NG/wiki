package net.atos.entng.wiki.h5p;

import io.vertx.core.Future;
import io.vertx.core.json.JsonObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

/**
 * Answers the H5P service about rights on the activities of a wiki page (subjects
 * {@code wiki.h5p.rights} and {@code wiki.h5p.readers}).
 */
public class H5PHostService {
	private final H5PHostStore store;

	public H5PHostService(final H5PHostStore store) {
		this.store = store;
	}

	/** One read of the wiki; everything false for an unknown wiki or page. */
	public Future<H5PRightsResponse> rights(final H5PRightsRequest request) {
		if (request == null || isBlank(request.getWikiId()) || isBlank(request.getUserId())) {
			return Future.succeededFuture(H5PRightsResponse.NONE);
		}
		return store.findWiki(request.getWikiId()).map(wiki -> wiki
				.map(w -> H5PHostRights.compute(w, request.getPageId(), request.getUserId(), request.getGroupIds()))
				.orElse(H5PRightsResponse.NONE));
	}

	/**
	 * One read of the wiki, then one query for the groups of all the requested users (none
	 * when the wiki or page is unknown).
	 */
	public Future<H5PReadersResponse> readers(final H5PReadersRequest request) {
		if (request == null || isBlank(request.getWikiId()) || request.getUserIds().isEmpty()) {
			return Future.succeededFuture(new H5PReadersResponse(Collections.emptyList()));
		}
		final List<String> userIds = new ArrayList<>(new LinkedHashSet<>(request.getUserIds()));
		userIds.removeIf(H5PHostService::isBlank);
		return store.findWiki(request.getWikiId()).compose(wiki -> {
			if (!wiki.isPresent() || userIds.isEmpty() || !hasPage(wiki.get(), request.getPageId())) {
				return Future.succeededFuture(new H5PReadersResponse(Collections.emptyList()));
			}
			return store.findGroupIds(userIds).map(groupIdsByUser -> new H5PReadersResponse(
					H5PHostRights.readers(wiki.get(), request.getPageId(), userIds, groupIdsByUser)));
		});
	}

	private static boolean hasPage(final JsonObject wiki, final String pageId) {
		if (isBlank(pageId)) {
			return true;
		}
		return Optional.ofNullable(wiki.getJsonArray("pages")).map(pages -> pages.stream()
				.anyMatch(page -> page instanceof JsonObject && pageId.equals(((JsonObject) page).getValue("_id"))))
				.orElse(false);
	}

	private static boolean isBlank(final String value) {
		return value == null || value.trim().isEmpty();
	}
}
