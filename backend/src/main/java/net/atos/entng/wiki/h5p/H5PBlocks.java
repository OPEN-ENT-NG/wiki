package net.atos.entng.wiki.h5p;

import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Removes the H5P activity blocks of a page copy.
 * <p>
 * An activity belongs to one wiki: the H5P service derives every right on it from the wiki
 * holding it, and never attaches an activity to another wiki by synchronization. A page copied
 * to another wiki therefore cannot keep the block of its source: it would display but nobody
 * would have any right on it. Until the service can copy the activity for the target wiki
 * (see the contract proposed in the commit message), the copy goes without its H5P blocks.
 * </p>
 */
public final class H5PBlocks {
	private static final Pattern HTML_BLOCK = Pattern.compile(
			"<div\\b[^>]*\\bdata-h5p-id\\s*=\\s*[\"'][0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}[\"'][^>]*>"
					+ "(?:\\s*<a\\b[^>]*>[^<]*</a>\\s*)?</div>",
			Pattern.CASE_INSENSITIVE);

	private H5PBlocks() {
	}

	/**
	 * Removes the blocks from the {@code jsonContent} and the {@code content} of a page, in place.
	 *
	 * @param page a page copy, may be null
	 * @return the distinct ids of the activities removed, empty when the page had none
	 */
	public static List<String> removeFromPage(final JsonObject page) {
		final List<String> removed = H5PContentIds.fromPage(page);
		if (page == null) {
			return removed;
		}
		final Object jsonContent = page.getValue("jsonContent");
		if (jsonContent instanceof JsonObject) {
			removeNodes((JsonObject) jsonContent);
			final JsonArray content = ((JsonObject) jsonContent).getJsonArray("content");
			if (content != null && content.isEmpty()) {
				// a document needs at least one block
				content.add(new JsonObject().put("type", "paragraph"));
			}
		}
		final Object html = page.getValue("content");
		if (html instanceof String && !((String) html).isEmpty()) {
			page.put("content", HTML_BLOCK.matcher((String) html).replaceAll(""));
		}
		return removed;
	}

	private static void removeNodes(final JsonObject node) {
		final Object children = node.getValue("content");
		if (!(children instanceof JsonArray)) {
			return;
		}
		final JsonArray kept = new JsonArray();
		for (final Object child : (JsonArray) children) {
			if (child instanceof JsonObject) {
				final JsonObject json = (JsonObject) child;
				if (H5PContentIds.NODE_TYPE.equals(json.getValue("type"))) {
					continue;
				}
				removeNodes(json);
			}
			kept.add(child);
		}
		node.put("content", kept);
	}
}
