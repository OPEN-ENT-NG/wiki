package net.atos.entng.wiki.h5p;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Collections;
import java.util.List;

/**
 * Subject {@code wiki.h5p.rights}, from the H5P service: rights of a user on the wiki page
 * holding an activity.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class H5PRightsRequest {
	private final String userId;
	private final List<String> groupIds;
	private final String wikiId;
	private final String pageId;

	@JsonCreator
	public H5PRightsRequest(@JsonProperty("userId") final String userId,
							@JsonProperty("groupIds") final List<String> groupIds,
							@JsonProperty("wikiId") final String wikiId,
							@JsonProperty("pageId") final String pageId) {
		this.userId = userId;
		this.groupIds = groupIds == null ? Collections.emptyList() : groupIds;
		this.wikiId = wikiId;
		this.pageId = pageId;
	}

	public String getUserId() {
		return userId;
	}

	/** Groups of the user, as in their session. */
	public List<String> getGroupIds() {
		return groupIds;
	}

	public String getWikiId() {
		return wikiId;
	}

	/** Absent while the page is being created: rights on the wiki then. */
	public String getPageId() {
		return pageId;
	}
}
