package edu.timeless.repository;

import edu.timeless.domain.ProcedureDefinition;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcedureDefinitionRepository extends JpaRepository<ProcedureDefinition, String> {
    java.util.List<ProcedureDefinition> findByActiveTrueOrderByCategoryAscTitleAsc();
}
