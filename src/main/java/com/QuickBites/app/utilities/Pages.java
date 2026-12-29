package com.QuickBites.app.utilities;

import com.QuickBites.app.Exception.BadRequestException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

public final class Pages {
    private Pages() {}

    public static PageRequest byId(int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new BadRequestException("Use a nonnegative page and a size between 1 and 100.");
        }
        return PageRequest.of(page, size, Sort.by("id").descending());
    }
}
