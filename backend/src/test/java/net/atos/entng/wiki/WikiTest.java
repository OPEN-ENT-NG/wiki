package net.atos.entng.wiki;

import org.junit.Test;

import static org.junit.Assert.assertTrue;

public class WikiTest {
	/** Default of {@code H5P_IMPORT_MAX_MB} in the Exercices service. */
	private static final long EXERCICES_IMPORT_MAX_SIZE = 200L * 1024 * 1024;

	@Test
	public void everyExerciseTheServiceAcceptsGoesWithTheWikis() {
		assertTrue(Wiki.EXERCICES_ARCHIVE_MAX_SIZE >= EXERCICES_IMPORT_MAX_SIZE);
	}
}
