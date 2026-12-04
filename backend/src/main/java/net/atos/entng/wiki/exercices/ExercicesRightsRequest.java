package net.atos.entng.wiki.exercices;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Collections;
import java.util.List;

/**
 * Subject {@code wiki.exercices.rights}, from the Exercices service: rights of a user on the
 * wiki hosting an exercise. Rights are those of the wiki, whatever the page holding the
 * exercise.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class ExercicesRightsRequest {
	private final String userId;
	private final List<String> groupIds;
	private final String resourceId;

	@JsonCreator
	public ExercicesRightsRequest(@JsonProperty("userId") final String userId,
								  @JsonProperty("groupIds") final List<String> groupIds,
								  @JsonProperty("resourceId") final String resourceId) {
		this.userId = userId;
		this.groupIds = groupIds == null ? Collections.emptyList() : groupIds;
		this.resourceId = resourceId;
	}

	public String getUserId() {
		return userId;
	}

	/** Groups of the user, as in their session. */
	public List<String> getGroupIds() {
		return groupIds;
	}

	/** The wiki hosting the exercise. */
	public String getResourceId() {
		return resourceId;
	}
}
