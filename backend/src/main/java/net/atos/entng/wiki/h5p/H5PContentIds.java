package net.atos.entng.wiki.h5p;

import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ids of the H5P activities embedded in a wiki page.
 * <p>
 * The editor stores an activity as an {@code h5p} node carrying its id alone:
 * {@code {"type": "h5p", "attrs": {"contentId": "<uuid>"}}} in the Tiptap JSON, rendered as
 * {@code <div class="h5p-activity" data-h5p-id="<uuid>">} in HTML. Ids are UUIDs and nothing
 * else, as in the editor node (@edifice.io/tiptap-extensions, {@code isH5PContentId}).
 * </p>
 */
public final class H5PContentIds {
	public static final String NODE_TYPE = "h5p";
	public static final String CONTENT_ID_ATTRIBUTE = "contentId";

	private static final Pattern CONTENT_ID = Pattern.compile(
			"^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$", Pattern.CASE_INSENSITIVE);
	private static final Pattern HTML_CONTENT_ID = Pattern.compile(
			"data-h5p-id\\s*=\\s*[\"']([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})[\"']",
			Pattern.CASE_INSENSITIVE);

	private H5PContentIds() {
	}

	public static boolean isContentId(final Object value) {
		return value instanceof String && CONTENT_ID.matcher((String) value).matches();
	}

	/**
	 * Ids of the activities of a stored page: its Tiptap JSON when present (the transformer
	 * output), its HTML otherwise (content saved while the transformer was unavailable).
	 *
	 * @param page a page as stored in the wiki document, may be null
	 * @return distinct ids in document order, empty when the page has no activity
	 */
	public static List<String> fromPage(final JsonObject page) {
		if (page == null) {
			return new ArrayList<>();
		}
		final Object jsonContent = page.getValue("jsonContent");
		if (jsonContent instanceof JsonObject) {
			return fromJsonContent((JsonObject) jsonContent);
		}
		final Object html = page.getValue("content");
		return html instanceof String ? fromHtml((String) html) : new ArrayList<>();
	}

	/**
	 * @param jsonContent Tiptap JSON document, may be null
	 * @return distinct ids of its {@code h5p} nodes, in document order
	 */
	public static List<String> fromJsonContent(final JsonObject jsonContent) {
		final Set<String> ids = new LinkedHashSet<>();
		collect(jsonContent, ids);
		return new ArrayList<>(ids);
	}

	/**
	 * @param html page HTML, may be null
	 * @return distinct ids of its {@code data-h5p-id} attributes, in document order
	 */
	public static List<String> fromHtml(final String html) {
		final Set<String> ids = new LinkedHashSet<>();
		if (html != null && !html.isEmpty()) {
			final Matcher matcher = HTML_CONTENT_ID.matcher(html);
			while (matcher.find()) {
				ids.add(matcher.group(1));
			}
		}
		return new ArrayList<>(ids);
	}

	private static void collect(final Object node, final Set<String> ids) {
		if (node instanceof JsonObject) {
			final JsonObject json = (JsonObject) node;
			if (NODE_TYPE.equals(json.getValue("type"))) {
				final Object attrs = json.getValue("attrs");
				if (attrs instanceof JsonObject) {
					final Object contentId = ((JsonObject) attrs).getValue(CONTENT_ID_ATTRIBUTE);
					if (isContentId(contentId)) {
						ids.add((String) contentId);
					}
				}
			}
			collect(json.getValue("content"), ids);
		} else if (node instanceof JsonArray) {
			for (final Object child : (JsonArray) node) {
				collect(child, ids);
			}
		}
	}
}
