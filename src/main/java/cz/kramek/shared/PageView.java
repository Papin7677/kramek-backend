package cz.kramek.shared;

import java.util.List;

/** One page of results. Our own record, so the API doesn't depend on Spring Data's Page format. */
public record PageView<T>(List<T> items, int page, int size, long total) {}
