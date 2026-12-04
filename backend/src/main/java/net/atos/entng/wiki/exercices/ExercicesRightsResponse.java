package net.atos.entng.wiki.exercices;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Reply to {@code wiki.exercices.rights}, on the whole wiki.
 * <ul>
 *   <li>{@code read}: can read the wiki, so play its exercises;</li>
 *   <li>{@code contrib}: can create or edit pages, so create and edit exercises and see results;</li>
 *   <li>{@code manage}: owner or manager of the wiki.</li>
 * </ul>
 * Everything is false for an unknown wiki.
 */
public class ExercicesRightsResponse {
	public static final ExercicesRightsResponse NONE = new ExercicesRightsResponse(false, false, false);

	private final boolean read;
	private final boolean contrib;
	private final boolean manage;

	@JsonCreator
	public ExercicesRightsResponse(@JsonProperty("read") final boolean read,
								   @JsonProperty("contrib") final boolean contrib,
								   @JsonProperty("manage") final boolean manage) {
		this.read = read;
		this.contrib = contrib;
		this.manage = manage;
	}

	@JsonProperty("read")
	public boolean isRead() {
		return read;
	}

	@JsonProperty("contrib")
	public boolean isContrib() {
		return contrib;
	}

	@JsonProperty("manage")
	public boolean isManage() {
		return manage;
	}

	@Override
	public boolean equals(final Object o) {
		if (this == o) return true;
		if (!(o instanceof ExercicesRightsResponse)) return false;
		final ExercicesRightsResponse that = (ExercicesRightsResponse) o;
		return read == that.read && contrib == that.contrib && manage == that.manage;
	}

	@Override
	public int hashCode() {
		return (read ? 4 : 0) + (contrib ? 2 : 0) + (manage ? 1 : 0);
	}

	@Override
	public String toString() {
		return "{read=" + read + ", contrib=" + contrib + ", manage=" + manage + "}";
	}
}
