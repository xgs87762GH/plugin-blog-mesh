package com.gordon.blogmesh.dto;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PostCardDto {
    private String title;
    private String summary;
    private String cover;
    private String permalink;
    private Instant publishedAt;
    private Instant updatedAt;
    /** Optional; null when peer/Counter does not provide. */
    private Integer visitCount;
    private Integer upvoteCount;
    private Integer commentCount;
    private String license;
}
