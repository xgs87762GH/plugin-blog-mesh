package com.gordon.blogmesh.dto;

import java.util.Collections;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PageResult<T> {
    private List<T> items;
    private int page;
    private int size;
    private long total;

    public static <T> PageResult<T> of(List<T> all, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        long total = all == null ? 0 : all.size();
        if (all == null || all.isEmpty()) {
            return PageResult.<T>builder()
                .items(Collections.emptyList())
                .page(safePage)
                .size(safeSize)
                .total(0)
                .build();
        }
        int from = Math.min((safePage - 1) * safeSize, all.size());
        int to = Math.min(from + safeSize, all.size());
        return PageResult.<T>builder()
            .items(all.subList(from, to))
            .page(safePage)
            .size(safeSize)
            .total(total)
            .build();
    }
}
