package net.atos.entng.wiki.exercices;

import io.vertx.core.Future;
import io.vertx.core.json.JsonObject;

import java.util.Optional;

/** Data needed to compute rights on the exercises of a wiki. */
public interface ExercicesHostStore {

	/**
	 * @return the wiki with {@code owner}, {@code title} and normalized {@code rights}, without its pages,
	 * empty if unknown
	 */
	Future<Optional<JsonObject>> findWiki(String wikiId);
}
