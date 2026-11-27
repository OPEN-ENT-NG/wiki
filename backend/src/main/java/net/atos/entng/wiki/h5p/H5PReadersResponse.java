package net.atos.entng.wiki.h5p;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Collections;
import java.util.List;

/**
 * Reply to {@code wiki.h5p.readers}: the requested users who can read the page, in request
 * order, with the same rule as {@code read} in {@link H5PRightsResponse}.
 */
public class H5PReadersResponse {
	private final List<String> readers;

	@JsonCreator
	public H5PReadersResponse(@JsonProperty("readers") final List<String> readers) {
		this.readers = readers == null ? Collections.emptyList() : readers;
	}

	@JsonProperty("readers")
	public List<String> getReaders() {
		return readers;
	}
}
