package net.atos.entng.wiki.h5p;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Collections;
import java.util.List;

/**
 * Subject {@code wiki.h5p.readers}, from the H5P service: which of these users can still read
 * the wiki page holding an activity (results of a class, for instance).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class H5PReadersRequest {
	private final String wikiId;
	private final String pageId;
	private final List<String> userIds;

	@JsonCreator
	public H5PReadersRequest(@JsonProperty("wikiId") final String wikiId,
							 @JsonProperty("pageId") final String pageId,
							 @JsonProperty("userIds") final List<String> userIds) {
		this.wikiId = wikiId;
		this.pageId = pageId;
		this.userIds = userIds == null ? Collections.emptyList() : userIds;
	}

	public String getWikiId() {
		return wikiId;
	}

	/** Absent: readers of the wiki. */
	public String getPageId() {
		return pageId;
	}

	public List<String> getUserIds() {
		return userIds;
	}
}
