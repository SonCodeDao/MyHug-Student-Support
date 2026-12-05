package edu.myhug.repository;

import edu.myhug.domain.KnowledgeArticle;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface KnowledgeArticleRepository extends JpaRepository<KnowledgeArticle, Long> {
    List<KnowledgeArticle> findByStatusOrderByTopicAscTitleAsc(String status);

    java.util.Optional<KnowledgeArticle> findFirstBySlugOrderByVersionNoDesc(String slug);
}
