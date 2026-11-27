package net.atos.entng.wiki.h5p;

import fr.wseduc.transformer.to.ContentTransformerResponse;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.core.logging.Logger;
import io.vertx.core.logging.LoggerFactory;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * When the wiki tells the H5P service about its activities, after a page was stored.
 * <p>
 * Fire and forget: the page is already saved, a failure is logged (by the
 * {@link H5PReferences} implementation, or here) and never reaches the caller.
 * </p>
 */
public final class H5PPageReferences {
	private static final Logger log = LoggerFactory.getLogger(H5PPageReferences.class);

	private H5PPageReferences() {
	}

	/** Activities of the content returned by the transformer (its JSON, else its HTML). */
	public static List<String> contentIdsOf(final ContentTransformerResponse transformed) {
		if (transformed == null) {
			return new ArrayList<>();
		}
		return transformed.getJsonContent() != null
				? H5PContentIds.fromJsonContent(transformed.getJsonContent())
				: H5PContentIds.fromHtml(transformed.getCleanHtml());
	}

	/**
	 * A page was written: sends its activities, unless it had none and still has none (most
	 * pages: no message at all).
	 *
	 * @param before activities stored before the write (empty for a new page)
	 * @param after  activities stored now
	 */
	public static void pageSaved(final H5PReferences references, final String wikiId, final String pageId,
								 final List<String> before, final List<String> after) {
		if (wikiId == null || pageId == null || (isEmpty(before) && isEmpty(after))) {
			return;
		}
		send(() -> references.sync(wikiId, pageId, after == null ? Collections.emptyList() : after),
				"sync wiki " + wikiId + " page " + pageId);
	}

	/** New pages (duplication, import): sends the activities of each page holding some. */
	public static void pagesCreated(final H5PReferences references, final String wikiId, final JsonArray pages) {
		for (final JsonObject page : pagesOf(pages)) {
			pageSaved(references, wikiId, page.getString("_id"), Collections.emptyList(), H5PContentIds.fromPage(page));
		}
	}

	/**
	 * The pages of a wiki were replaced (generation by the AI): sends the activities of the
	 * pages that had or have some, deletes the references of the removed pages that had some.
	 */
	public static void pagesReplaced(final H5PReferences references, final String wikiId,
									 final JsonArray before, final JsonArray after) {
		final Map<String, List<String>> beforeByPage = new HashMap<>();
		for (final JsonObject page : pagesOf(before)) {
			beforeByPage.put(page.getString("_id"), H5PContentIds.fromPage(page));
		}
		for (final JsonObject page : pagesOf(after)) {
			final String pageId = page.getString("_id");
			pageSaved(references, wikiId, pageId, beforeByPage.remove(pageId), H5PContentIds.fromPage(page));
		}
		beforeByPage.forEach((pageId, contentIds) -> {
			if (!isEmpty(contentIds)) {
				send(() -> references.deletePage(wikiId, pageId), "delete wiki " + wikiId + " page " + pageId);
			}
		});
	}

	/** Pages were deleted: deletes their references (their content is not loaded). */
	public static void pagesDeleted(final H5PReferences references, final String wikiId, final Collection<String> pageIds) {
		if (wikiId == null || pageIds == null) {
			return;
		}
		for (final String pageId : pageIds) {
			if (pageId != null) {
				send(() -> references.deletePage(wikiId, pageId), "delete wiki " + wikiId + " page " + pageId);
			}
		}
	}

	/** Whole wikis were deleted: deletes all their references. */
	public static void wikisDeleted(final H5PReferences references, final Collection<String> wikiIds) {
		if (wikiIds == null) {
			return;
		}
		for (final String wikiId : wikiIds) {
			if (wikiId != null) {
				send(() -> references.deleteWiki(wikiId), "delete wiki " + wikiId);
			}
		}
	}

	private static void send(final Runnable request, final String description) {
		try {
			request.run();
		} catch (RuntimeException e) {
			log.warn("Could not send H5P references request (" + description + ")", e);
		}
	}

	private static List<JsonObject> pagesOf(final JsonArray pages) {
		final List<JsonObject> result = new ArrayList<>();
		if (pages != null) {
			for (final Object page : pages) {
				if (page instanceof JsonObject && ((JsonObject) page).getValue("_id") instanceof String) {
					result.add((JsonObject) page);
				}
			}
		}
		return result;
	}

	private static boolean isEmpty(final List<String> contentIds) {
		return contentIds == null || contentIds.isEmpty();
	}
}
