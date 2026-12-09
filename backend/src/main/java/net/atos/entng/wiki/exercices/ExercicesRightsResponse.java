package net.atos.entng.wiki.exercices;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Objects;

/**
 * Reply to {@code wiki.exercices.rights}, on the whole wiki.
 * <ul>
 *   <li>{@code read}: can read the wiki, so play its exercises;</li>
 *   <li>{@code contrib}: can create or edit pages, so create and edit exercises and see results;</li>
 *   <li>{@code manage}: owner or manager of the wiki;</li>
 *   <li>{@code name}: optional, the title of the wiki, only for a user who can read it; absent
 *   otherwise (added without changing the rest of the contract).</li>
 * </ul>
 * Everything is false, and no name, for an unknown wiki.
 */
public class ExercicesRightsResponse {
	public static final ExercicesRightsResponse NONE = new ExercicesRightsResponse(false, false, false);

	private final boolean read;
	private final boolean contrib;
	private final boolean manage;
	private final String name;

	public ExercicesRightsResponse(final boolean read, final boolean contrib, final boolean manage) {
		this(read, contrib, manage, null);
	}

	@JsonCreator
	public ExercicesRightsResponse(@JsonProperty("read") final boolean read,
								   @JsonProperty("contrib") final boolean contrib,
								   @JsonProperty("manage") final boolean manage,
								   @JsonProperty("name") final String name) {
		this.read = read;
		this.contrib = contrib;
		this.manage = manage;
		this.name = name;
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

	/** Title of the wiki; null when unknown or not readable, then absent from the reply. */
	@JsonProperty("name")
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public String getName() {
		return name;
	}

	@Override
	public boolean equals(final Object o) {
		if (this == o) return true;
		if (!(o instanceof ExercicesRightsResponse)) return false;
		final ExercicesRightsResponse that = (ExercicesRightsResponse) o;
		return read == that.read && contrib == that.contrib && manage == that.manage
				&& Objects.equals(name, that.name);
	}

	@Override
	public int hashCode() {
		return Objects.hash(read, contrib, manage, name);
	}

	@Override
	public String toString() {
		return "{read=" + read + ", contrib=" + contrib + ", manage=" + manage
				+ (name == null ? "" : ", name=" + name) + "}";
	}
}
