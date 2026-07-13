package com.software.bpm_backend.policy.domain.model;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.Instant;
import java.util.List;

@Getter
@Setter
@Builder
public class CollaborationMetadata {

    @Field("allowed_editors")
    private List<String> allowedEditors;

    @Field("original_author")
    private AuthorInfo originalAuthor;

    private List<CollaboratorInfo> collaborators;

    @Field("published_by")
    private String publishedBy;

    @Field("published_at")
    private Instant publishedAt;

    @Getter
    @Setter
    @Builder
    public static class AuthorInfo {
        @Field("user_id")
        private String userId;
        private String name;
    }

    @Getter
    @Setter
    @Builder
    public static class CollaboratorInfo {
        @Field("user_id")
        private String userId;
        private String name;
        @Field("last_edited_at")
        private Instant lastEditedAt;
    }
}
