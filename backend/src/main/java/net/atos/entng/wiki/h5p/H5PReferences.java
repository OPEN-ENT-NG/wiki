package net.atos.entng.wiki.h5p;

import io.vertx.core.Future;

import java.util.List;

/**
 * Tells the H5P service (edifice-h5p) where its activities are used: it keeps one reference
 * per wiki page holding an activity, and counts results per reference and per student.
 */
public interface H5PReferences {
	String APP = "wiki";
	String SYNC_SUBJECT = "h5p.references.sync";
	String DELETE_SUBJECT = "h5p.references.delete";

	/** Platforms without the H5P service. */
	H5PReferences NOOP = new H5PReferences() {
		@Override
		public Future<Void> sync(final String wikiId, final String pageId, final List<String> contentIds) {
			return Future.succeededFuture();
		}

		@Override
		public Future<Void> deletePage(final String wikiId, final String pageId) {
			return Future.succeededFuture();
		}

		@Override
		public Future<Void> deleteWiki(final String wikiId) {
			return Future.succeededFuture();
		}
	};

	/**
	 * {@code h5p.references.sync}: the activities present in a saved page, all of them (an
	 * empty list removes the references of the page).
	 */
	Future<Void> sync(String wikiId, String pageId, List<String> contentIds);

	/** {@code h5p.references.delete} with {@code sub}: a page was deleted. */
	Future<Void> deletePage(String wikiId, String pageId);

	/** {@code h5p.references.delete} without {@code sub}: a whole wiki was deleted. */
	Future<Void> deleteWiki(String wikiId);
}
