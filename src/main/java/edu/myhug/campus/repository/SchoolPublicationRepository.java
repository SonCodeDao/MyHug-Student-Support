package edu.myhug.campus.repository;

import edu.myhug.campus.domain.SchoolPublication;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.util.*;

public interface SchoolPublicationRepository extends JpaRepository<SchoolPublication, Long> {
    List<SchoolPublication> findByKindAndStatusOrderByPublishedAtDesc(String kind, String status);

    Optional<SchoolPublication> findBySlug(String slug);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from SchoolPublication p where p.publicationId=:id")
    Optional<SchoolPublication> lockById(@Param("id") Long id);
}
