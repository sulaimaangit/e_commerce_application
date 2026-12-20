package com.example.catalog_service.service;

import java.util.Locale;
import java.util.function.Predicate;

final class Slugs {
    private Slugs() { }

    static String of(String name) {
        String slug = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        return slug.isEmpty() ? "item" : slug;
    }

    /** Returns the base slug, or base-2, base-3, ... until {@code taken} says the candidate is free. */
    static String unique(String name, Predicate<String> taken) {
        String base = of(name);
        String candidate = base;
        for (int suffix = 2; taken.test(candidate); suffix++) {
            candidate = base + "-" + suffix;
        }
        return candidate;
    }
}
