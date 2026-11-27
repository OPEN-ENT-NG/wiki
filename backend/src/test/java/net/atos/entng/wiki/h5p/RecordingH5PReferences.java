package net.atos.entng.wiki.h5p;

import io.vertx.core.Future;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Records the C and D requests instead of sending them; can fail them on demand. */
public class RecordingH5PReferences implements H5PReferences {
	public final List<String> calls = Collections.synchronizedList(new ArrayList<>());
	/** null: requests succeed; "future": they fail; "throw": the call itself throws. */
	public volatile String failure;

	@Override
	public Future<Void> sync(final String wikiId, final String pageId, final List<String> contentIds) {
		return record("sync " + wikiId + " " + pageId + " " + contentIds);
	}

	@Override
	public Future<Void> deletePage(final String wikiId, final String pageId) {
		return record("delete " + wikiId + " " + pageId);
	}

	@Override
	public Future<Void> deleteWiki(final String wikiId) {
		return record("delete " + wikiId);
	}

	private Future<Void> record(final String call) {
		calls.add(call);
		if ("throw".equals(failure)) {
			throw new IllegalStateException("H5P service unavailable");
		}
		return "future".equals(failure) ? Future.failedFuture("H5P service unavailable") : Future.succeededFuture();
	}
}
