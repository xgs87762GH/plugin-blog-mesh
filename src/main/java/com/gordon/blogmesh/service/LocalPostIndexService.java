package com.gordon.blogmesh.service;

import com.gordon.blogmesh.config.MeshSettings;
import com.gordon.blogmesh.dto.PageResult;
import com.gordon.blogmesh.dto.PostCardDto;
import java.util.Comparator;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Mono;
import run.halo.app.core.extension.content.Post;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.ReactiveExtensionClient;
import run.halo.app.infra.ExternalLinkProcessor;

@Service
@RequiredArgsConstructor
public class LocalPostIndexService {

    private final ReactiveExtensionClient client;
    private final ExternalLinkProcessor externalLinkProcessor;

    public Mono<PageResult<PostCardDto>> listExposedPosts(MeshSettings settings, int page, int size) {
        return listExposedCards(settings)
            .map(cards -> PageResult.of(cards, page, size));
    }

    public Mono<Long> countExposedPosts(MeshSettings settings) {
        return listExposedCards(settings).map(list -> (long) list.size());
    }

    private Mono<java.util.List<PostCardDto>> listExposedCards(MeshSettings settings) {
        return client.listAll(Post.class, new ListOptions(), Sort.unsorted())
            .filter(post -> isExposed(post, settings))
            .map(post -> {
                String permalink = post.getStatusOrDefault().getPermalink();
                String absolute = StringUtils.hasText(permalink)
                    ? externalLinkProcessor.processLink(permalink)
                    : permalink;
                return toCard(post, absolute);
            })
            .sort(Comparator.comparing(PostCardDto::getPublishedAt,
                Comparator.nullsLast(Comparator.reverseOrder())))
            .collectList();
    }

    public boolean isExposed(Post post, MeshSettings settings) {
        if (post == null || post.getSpec() == null || post.getMetadata() == null) {
            return false;
        }
        if (post.isDeleted() || !post.isPublished()) {
            return false;
        }
        String mode = settings == null || !StringUtils.hasText(settings.getExposeMode())
            ? "PUBLIC_ONLY"
            : settings.getExposeMode();
        if ("ALL_PUBLISHED".equalsIgnoreCase(mode)) {
            return true;
        }
        return Post.isPublic(post.getSpec());
    }

    public PostCardDto toCard(Post post, String absolutePermalink) {
        Post.PostSpec spec = post.getSpec();
        Post.PostStatus status = post.getStatusOrDefault();
        String summary = status.getExcerpt();
        if (!StringUtils.hasText(summary) && spec.getExcerpt() != null) {
            summary = spec.getExcerpt().getRaw();
        }
        return PostCardDto.builder()
            .title(spec.getTitle())
            .summary(summary)
            .cover(spec.getCover())
            .permalink(absolutePermalink)
            .publishedAt(spec.getPublishTime())
            .updatedAt(Objects.requireNonNullElse(status.getLastModifyTime(), spec.getPublishTime()))
            .build();
    }
}
