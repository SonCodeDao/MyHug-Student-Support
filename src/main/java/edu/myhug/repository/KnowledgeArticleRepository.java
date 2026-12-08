package edu.myhug.repository;

import edu.myhug.domain.KnowledgeArticle;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface KnowledgeArticleRepository extends JpaRepository<KnowledgeArticle, Long> {
  List<KnowledgeArticle> findByStatusOrderByTopicAscTitleAsc(String status);

  java.util.Optional<KnowledgeArticle> findFirstBySlugOrderByVersionNoDesc(String slug);
}
