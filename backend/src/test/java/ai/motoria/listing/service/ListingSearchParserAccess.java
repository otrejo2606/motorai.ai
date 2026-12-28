package ai.motoria.listing.service;

import ai.motoria.listing.domain.ListingCategory;

import java.util.List;

/** Test access to the package-private category expansion of the search parser. */
public final class ListingSearchParserAccess {

    private ListingSearchParserAccess() {
    }

    public static List<ListingCategory> categories(List<String> raw) {
        return ListingSearchParser.categories(raw);
    }
}
