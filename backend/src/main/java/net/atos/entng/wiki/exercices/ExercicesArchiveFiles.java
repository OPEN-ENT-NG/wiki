package net.atos.entng.wiki.exercices;

import io.vertx.core.buffer.Buffer;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Packages of exercises in the wiki folder of an archive.
 * <p>
 * They lie next to the wiki documents, as {@code exercice_<wikiId>_<activityId>.h5p}, and
 * not in a sub-folder: on import, entcore takes every sub-folder of the application folder
 * for a folder of workspace documents (like {@code Documents}), stores its files in the
 * workspace and rewrites the UUIDs found in their names everywhere in the wiki documents.
 * The wiki import skips them ({@link #isZip}), the wiki id in the name tells which
 * imported wiki hosts each exercise.
 * </p>
 */
public final class ExercicesArchiveFiles {
	public static final String EXTENSION = ".h5p";
	private static final String PREFIX = "exercice_";
	/** Wiki ids are UUIDs (or other plain ids): nothing that could escape the folder. */
	private static final Pattern WIKI_ID = Pattern.compile("^[A-Za-z0-9-]{1,64}$");
	private static final Pattern FILE_NAME = Pattern.compile("^" + PREFIX + "([A-Za-z0-9-]{1,64})_("
			+ "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})" + Pattern.quote(EXTENSION) + "$");

	private ExercicesArchiveFiles() {
	}

	/** @return the file name, empty when an id could not be part of a file name */
	public static Optional<String> fileName(final String wikiId, final String activityId) {
		if (wikiId == null || !WIKI_ID.matcher(wikiId).matches() || !ExercicesActivityIds.isActivityId(activityId)) {
			return Optional.empty();
		}
		return Optional.of(PREFIX + wikiId + "_" + activityId.toLowerCase(Locale.ROOT) + EXTENSION);
	}

	/** @return the wiki and the exercise of a package file name, empty for any other file */
	public static Optional<PackageFile> parse(final String fileName) {
		if (fileName == null) {
			return Optional.empty();
		}
		final Matcher matcher = FILE_NAME.matcher(fileName);
		return matcher.matches()
				? Optional.of(new PackageFile(matcher.group(1), matcher.group(2)))
				: Optional.empty();
	}

	/** Whether a file is a ZIP archive (an {@code .h5p} package), never a wiki document. */
	public static boolean isZip(final Buffer content) {
		return content != null && content.length() >= 4
				&& content.getByte(0) == 'P' && content.getByte(1) == 'K'
				&& content.getByte(2) == 3 && content.getByte(3) == 4;
	}

	/** A package file: the exercise and the wiki hosting it when exported. */
	public static final class PackageFile {
		private final String wikiId;
		private final String activityId;

		PackageFile(final String wikiId, final String activityId) {
			this.wikiId = wikiId;
			this.activityId = activityId;
		}

		public String getWikiId() {
			return wikiId;
		}

		public String getActivityId() {
			return activityId;
		}
	}
}
