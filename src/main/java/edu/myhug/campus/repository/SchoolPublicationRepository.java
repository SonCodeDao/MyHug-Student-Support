package edu.myhug.campus.repository;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import edu.myhug.campus.domain.SchoolPublication;
public interface SchoolPublicationRepository extends JpaRepository<SchoolPublication,Long> {
 List<SchoolPublication> findByKindAndStatusOrderByPublishedAtDesc(String kind,String status);
 Optional<SchoolPublication> findBySlug(String slug);
 @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select p from SchoolPublication p where p.publicationId=:id")
 Optional<SchoolPublication> lockById(@Param("id") Long id);
}
