package edu.myhug.repository;

import edu.myhug.domain.CampusService;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CampusServiceRepository extends JpaRepository<CampusService, String> {
    List<CampusService> findByActiveTrueOrderByCategoryAscNameAsc();

    List<CampusService> findByActiveTrueAndQueueAvailableTrueOrderByNameAsc();

    List<CampusService> findByActiveTrueAndOnlineAvailableTrueOrderByNameAsc();

    java.util.Optional<CampusService> findByServiceIdAndActiveTrue(String serviceId);

    @Query(
            "select s from CampusService s where s.active = true and "
                    + "(:keyword is null or lower(s.name) like lower(concat('%', :keyword, '%')) "
                    + "or lower(s.description) like lower(concat('%', :keyword, '%'))) and "
                    + "(:category is null or s.category = :category) and "
                    + "(:channel = 'all' or (:channel = 'online' and s.onlineAvailable = true) "
                    + "or (:channel = 'queue' and s.queueAvailable = true))")
    Page<CampusService> searchPublicServices(
            @Param("keyword") String keyword,
            @Param("category") String category,
            @Param("channel") String channel,
            Pageable pageable);

    @Query(
            "select distinct s.category from CampusService s where s.active = true order by"
                    + " s.category")
    List<String> findActiveCategories();
}
