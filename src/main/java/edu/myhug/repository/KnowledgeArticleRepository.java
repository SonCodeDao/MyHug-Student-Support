package edu.myhug.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import edu.myhug.domain.KnowledgeArticle;

public interface KnowledgeArticleRepository extends JpaRepository<KnowledgeArticle, Long> {
    List<KnowledgeArticle> findByStatusOrderByTopicAscTitleAsc(String status);
    java.util.Optional<KnowledgeArticle> findFirstBySlugOrderByVersionNoDesc(String slug);
}
