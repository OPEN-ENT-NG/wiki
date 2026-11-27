package net.atos.entng.wiki.h5p;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Reply to {@code wiki.h5p.rights}.
 * <ul>
 *   <li>{@code read}: can read the wiki; on a hidden page, only managers and the page author;</li>
 *   <li>{@code contrib}: can create or edit pages;</li>
 *   <li>{@code manage}: manager of the wiki.</li>
 * </ul>
 * Everything is false for an unknown wiki or page.
 */
public class H5PRightsResponse {
	public static final H5PRightsResponse NONE = new H5PRightsResponse(false, false, false);

	private final boolean read;
	private final boolean contrib;
	private final boolean manage;

	@JsonCreator
	public H5PRightsResponse(@JsonProperty("read") final boolean read,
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
		if (!(o instanceof H5PRightsResponse)) return false;
		final H5PRightsResponse that = (H5PRightsResponse) o;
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
