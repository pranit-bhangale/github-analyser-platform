package org.github.engine.source.application.repository;

import org.github.engine.source.entity.RepoMetadata;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface RepoMetadataRepository extends JpaRepository<RepoMetadata, UUID> {

    @Query("""
            SELECT r FROM RepoMetadata r
            WHERE r.userId = :userId
            ORDER BY r.pushedAt DESC NULLS LAST, r.fullName ASC
            """)
    List<RepoMetadata> findAllByUserIdOrdered(@Param("userId") UUID userId);

    List<RepoMetadata> findAllByUserIdAndGithubRepoIdIn(UUID userId, Collection<Long> githubRepoIds);

    boolean existsByUserId(UUID userId);

    @Modifying
    @Query("""
            DELETE FROM RepoMetadata r
            WHERE r.userId = :userId AND r.githubRepoId NOT IN :retainedGithubRepoIds
            """)
    int deleteByUserIdAndGithubRepoIdNotIn(
            @Param("userId") UUID userId,
            @Param("retainedGithubRepoIds") Collection<Long> retainedGithubRepoIds
    );

    @Modifying
    @Query("DELETE FROM RepoMetadata r WHERE r.userId = :userId")
    int deleteAllByUserId(@Param("userId") UUID userId);
}
