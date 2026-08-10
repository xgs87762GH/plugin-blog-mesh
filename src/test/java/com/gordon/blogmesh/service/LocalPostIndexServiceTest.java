package com.gordon.blogmesh.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gordon.blogmesh.config.MeshSettings;
import com.gordon.blogmesh.dto.PageResult;
import com.gordon.blogmesh.dto.PostCardDto;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import run.halo.app.core.extension.Counter;
import run.halo.app.core.extension.content.Post;
import run.halo.app.extension.Metadata;

class LocalPostIndexServiceTest {

    private LocalPostIndexService service;

    @BeforeEach
    void setUp() {
        service = new LocalPostIndexService(null, null);
    }

    @Test
    void publicOnlyExcludesInternalPublished() {
        MeshSettings settings = new MeshSettings();
        settings.setExposeMode("PUBLIC_ONLY");

        assertTrue(service.isExposed(published(Post.VisibleEnum.PUBLIC), settings));
        assertFalse(service.isExposed(published(Post.VisibleEnum.INTERNAL), settings));
        assertFalse(service.isExposed(draft(Post.VisibleEnum.PUBLIC), settings));
    }

    @Test
    void allPublishedIncludesInternal() {
        MeshSettings settings = new MeshSettings();
        settings.setExposeMode("ALL_PUBLISHED");

        assertTrue(service.isExposed(published(Post.VisibleEnum.PUBLIC), settings));
        assertTrue(service.isExposed(published(Post.VisibleEnum.INTERNAL), settings));
        assertFalse(service.isExposed(draft(Post.VisibleEnum.PUBLIC), settings));
    }

    @Test
    void toCardMapsMetadataWithoutBody() {
        Post post = published(Post.VisibleEnum.PUBLIC);
        post.getSpec().setTitle("Hello");
        post.getSpec().setCover("https://cdn.example/cover.png");
        post.getSpec().setPublishTime(Instant.parse("2026-01-02T03:04:05Z"));
        post.getStatusOrDefault().setExcerpt("summary text");
        post.getStatusOrDefault().setPermalink("/archives/hello");
        post.getStatusOrDefault().setLastModifyTime(Instant.parse("2026-01-03T00:00:00Z"));

        PostCardDto card = service.toCard(post, "https://blog.example.com/archives/hello");
        assertEquals("Hello", card.getTitle());
        assertEquals("summary text", card.getSummary());
        assertEquals("https://cdn.example/cover.png", card.getCover());
        assertEquals("https://blog.example.com/archives/hello", card.getPermalink());
        assertEquals(Instant.parse("2026-01-02T03:04:05Z"), card.getPublishedAt());
        assertEquals(Instant.parse("2026-01-03T00:00:00Z"), card.getUpdatedAt());
    }

    @Test
    void applyCounterMapsVisitUpvoteAndApprovedComment() {
        PostCardDto card = PostCardDto.builder().title("t").build();
        Counter counter = new Counter();
        counter.setVisit(10);
        counter.setUpvote(3);
        counter.setApprovedComment(2);
        counter.setTotalComment(5);
        LocalPostIndexService.applyCounter(card, counter);
        assertEquals(10, card.getVisitCount());
        assertEquals(3, card.getUpvoteCount());
        assertEquals(2, card.getCommentCount());
    }

    @Test
    void counterNameUsesPluralDotGroupSlashName() {
        String name = LocalPostIndexService.counterNameForPost("5152aea5-c2e8-4717-8bba-2263d46e19d5");
        assertEquals("posts.content.halo.run/5152aea5-c2e8-4717-8bba-2263d46e19d5", name);
    }

    @Test
    void pageResultSlicesItems() {
        List<PostCardDto> all = List.of(
            PostCardDto.builder().title("1").build(),
            PostCardDto.builder().title("2").build(),
            PostCardDto.builder().title("3").build()
        );
        PageResult<PostCardDto> page = PageResult.of(all, 2, 1);
        assertEquals(1, page.getItems().size());
        assertEquals("2", page.getItems().get(0).getTitle());
        assertEquals(3, page.getTotal());
    }

    private static Post published(Post.VisibleEnum visible) {
        Post post = base(visible);
        post.getMetadata().setLabels(Map.of(Post.PUBLISHED_LABEL, "true"));
        post.getSpec().setPublish(true);
        return post;
    }

    private static Post draft(Post.VisibleEnum visible) {
        Post post = base(visible);
        post.getMetadata().setLabels(Map.of(Post.PUBLISHED_LABEL, "false"));
        post.getSpec().setPublish(false);
        return post;
    }

    private static Post base(Post.VisibleEnum visible) {
        Post post = new Post();
        Metadata metadata = new Metadata();
        metadata.setName("post-1");
        post.setMetadata(metadata);
        Post.PostSpec spec = new Post.PostSpec();
        spec.setTitle("t");
        spec.setSlug("s");
        spec.setDeleted(false);
        spec.setVisible(visible);
        post.setSpec(spec);
        return post;
    }
}
