package net.atos.entng.wiki.h5p;

import io.vertx.core.Future;
import io.vertx.core.json.JsonObject;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Data needed to compute rights on the H5P activities of a wiki. */
public interface H5PHostStore {

	/**
	 * @return the wiki with {@code owner}, normalized {@code rights} and its pages
	 * ({@code _id}, {@code isVisible}, {@code author}, no content), empty if unknown
	 */
	Future<Optional<JsonObject>> findWiki(String wikiId);

	/**
	 * Groups of several users in one query.
	 *
	 * @return group ids by user id; users without group may be missing
	 */
	Future<Map<String, List<String>>> findGroupIds(Collection<String> userIds);
}
