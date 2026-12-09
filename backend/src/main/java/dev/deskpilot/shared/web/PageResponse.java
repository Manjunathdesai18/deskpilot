package dev.deskpilot.shared.web;

import java.util.List;

public record PageResponse<T>(List<T> items, String nextCursor, long total) {

    public static <T> PageResponse<T> of(List<T> items, String nextCursor, long total) {
        return new PageResponse<>(items, nextCursor, total);
    }
}
