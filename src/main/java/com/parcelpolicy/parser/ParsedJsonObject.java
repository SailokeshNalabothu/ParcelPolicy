package com.parcelpolicy.parser;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Immutable flat JSON object representation preserving deterministic key insertion order.
 */
public final class ParsedJsonObject {

    private static final ParsedJsonObject EMPTY = new ParsedJsonObject(Map.of());

    private final Map<String, ParsedValue> entries;

    public ParsedJsonObject(Map<String, ParsedValue> entries) {
        Objects.requireNonNull(entries, "entries must not be null");
        this.entries = Collections.unmodifiableMap(new LinkedHashMap<>(entries));
    }

    public static ParsedJsonObject empty() {
        return EMPTY;
    }

    public int size() {
        return entries.size();
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    public boolean containsKey(String key) {
        return entries.containsKey(key);
    }

    public Optional<ParsedValue> get(String key) {
        return Optional.ofNullable(entries.get(key));
    }

    public Set<String> keys() {
        return entries.keySet();
    }

    public Map<String, ParsedValue> entries() {
        return entries;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ParsedJsonObject that)) {
            return false;
        }
        return entries.equals(that.entries);
    }

    @Override
    public int hashCode() {
        return entries.hashCode();
    }
}
