package net.atos.entng.wiki.exercices;

import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ids of the exercises embedded in wiki pages.
 * <p>
 * The editor stores an exercise as an {@code h5p} node carrying its id alone (extension
 * {@code H5P} of {@code @edifice.io/tiptap-extensions}, extended by {@code Exercices}):
 * {@code {"type": "h5p", "attrs": {"activityId": "<uuid>"}}} in the Tiptap JSON
 * ({@code jsonContent}), rendered in the HTML ({@code content}) as
 * {@code <div data-type="h5p" data-activity-id="<uuid>"><a href="/exercices/embed/<uuid>">}.
 * Ids are UUIDs and nothing else, as in the editor node ({@code isH5PActivityId}).
 * </p>
 */
public final class ExercicesActivityIds {
	public static final String NODE_TYPE = "h5p";
	public static final String ACTIVITY_ID_ATTRIBUTE = "activityId";

	private static final String UUID = "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";
	private static final Pattern ACTIVITY_ID = Pattern.compile("^" + UUID + "$");
	private static final Pattern HTML_ACTIVITY_ID = Pattern.compile(
			"data-activity-id\\s*=\\s*[\"'](" + UUID + ")[\"']", Pattern.CASE_INSENSITIVE);
	/** A UUID that is not part of a longer hexadecimal string. */
	private static final Pattern UUID_TOKEN = Pattern.compile("(?<![0-9a-fA-F])" + UUID + "(?![0-9a-fA-F])");

	private ExercicesActivityIds() {
	}

	public static boolean isActivityId(final Object value) {
		return value instanceof String && ACTIVITY_ID.matcher((String) value).matches();
	}

	/**
	 * @param pages pages as stored in a wiki document, may be null
	 * @return distinct ids of the exercises of all the pages, in document order
	 */
	public static List<String> fromPages(final JsonArray pages) {
		final Set<String> ids = new LinkedHashSet<>();
		if (pages != null) {
			for (final Object page : pages) {
				if (page instanceof JsonObject) {
					ids.addAll(fromPage((JsonObject) page));
				}
			}
		}
		return new ArrayList<>(ids);
	}

	/**
	 * Ids of the exercises of a stored page: those of its Tiptap JSON, then those of its HTML
	 * (both are read, in case one of them is missing or outdated).
	 *
	 * @param page a page as stored in the wiki document, may be null
	 * @return distinct ids in document order, empty when the page has no exercise
	 */
	public static List<String> fromPage(final JsonObject page) {
		final Set<String> ids = new LinkedHashSet<>();
		if (page != null) {
			final Object jsonContent = page.getValue("jsonContent");
			if (jsonContent instanceof JsonObject) {
				ids.addAll(fromJsonContent((JsonObject) jsonContent));
			}
			final Object html = page.getValue("content");
			if (html instanceof String) {
				ids.addAll(fromHtml((String) html));
			}
		}
		return new ArrayList<>(ids);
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
	 * @return distinct ids of its {@code data-activity-id} attributes, in document order
	 */
	public static List<String> fromHtml(final String html) {
		final Set<String> ids = new LinkedHashSet<>();
		if (html != null && !html.isEmpty()) {
			final Matcher matcher = HTML_ACTIVITY_ID.matcher(html);
			while (matcher.find()) {
				ids.add(matcher.group(1).toLowerCase(Locale.ROOT));
			}
		}
		return new ArrayList<>(ids);
	}

	/**
	 * Replaces old ids by new ones in the HTML and the Tiptap JSON of a page, wherever they
	 * appear ({@code data-activity-id}, fallback link {@code /exercices/embed/<id>},
	 * {@code attrs.activityId}), like entcore replaces the ids of imported resources.
	 *
	 * @param page   a page as stored in the wiki document, modified in place
	 * @param newIds new id by old id (lower case)
	 * @return whether the page changed
	 */
	public static boolean replaceInPage(final JsonObject page, final Map<String, String> newIds) {
		if (page == null || newIds == null || newIds.isEmpty()) {
			return false;
		}
		boolean changed = false;
		final Object html = page.getValue("content");
		if (html instanceof String) {
			final String replaced = replaceInString((String) html, newIds);
			if (!replaced.equals(html)) {
				page.put("content", replaced);
				changed = true;
			}
		}
		final Object jsonContent = page.getValue("jsonContent");
		if (jsonContent instanceof JsonObject) {
			changed |= replaceInJson((JsonObject) jsonContent, newIds);
		}
		return changed;
	}

	/**
	 * @param newIds new id by old id (lower case)
	 * @return {@code value} where every id of {@code newIds} is replaced
	 */
	public static String replaceInString(final String value, final Map<String, String> newIds) {
		if (value == null || value.isEmpty() || newIds == null || newIds.isEmpty()) {
			return value;
		}
		final Matcher matcher = UUID_TOKEN.matcher(value);
		final StringBuffer result = new StringBuffer(value.length());
		boolean found = false;
		while (matcher.find()) {
			final String newId = newIds.get(matcher.group().toLowerCase(Locale.ROOT));
			if (newId != null) {
				matcher.appendReplacement(result, Matcher.quoteReplacement(newId));
				found = true;
			}
		}
		if (!found) {
			return value;
		}
		matcher.appendTail(result);
		return result.toString();
	}

	/**
	 * Replaces the ids in every string of a JSON tree, in place.
	 *
	 * @return whether the tree changed
	 */
	public static boolean replaceInJson(final Object node, final Map<String, String> newIds) {
		boolean changed = false;
		if (node instanceof JsonObject) {
			final JsonObject json = (JsonObject) node;
			for (final String field : new ArrayList<>(json.fieldNames())) {
				final Object value = json.getValue(field);
				if (value instanceof String) {
					final String replaced = replaceInString((String) value, newIds);
					if (!replaced.equals(value)) {
						json.put(field, replaced);
						changed = true;
					}
				} else {
					changed |= replaceInJson(value, newIds);
				}
			}
		} else if (node instanceof JsonArray) {
			final JsonArray array = (JsonArray) node;
			for (int i = 0; i < array.size(); i++) {
				final Object value = array.getValue(i);
				if (value instanceof String) {
					final String replaced = replaceInString((String) value, newIds);
					if (!replaced.equals(value)) {
						array.set(i, replaced);
						changed = true;
					}
				} else {
					changed |= replaceInJson(value, newIds);
				}
			}
		}
		return changed;
	}

	private static void collect(final Object node, final Set<String> ids) {
		if (node instanceof JsonObject) {
			final JsonObject json = (JsonObject) node;
			if (NODE_TYPE.equals(json.getValue("type"))) {
				final Object attrs = json.getValue("attrs");
				if (attrs instanceof JsonObject) {
					final Object activityId = ((JsonObject) attrs).getValue(ACTIVITY_ID_ATTRIBUTE);
					if (isActivityId(activityId)) {
						ids.add(((String) activityId).toLowerCase(Locale.ROOT));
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
