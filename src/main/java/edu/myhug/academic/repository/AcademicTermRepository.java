package edu.myhug.academic.repository;

import edu.myhug.academic.domain.AcademicTerm;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AcademicTermRepository extends JpaRepository<AcademicTerm, String> {
    List<AcademicTerm> findAllByOrderByStartsOnDesc();
}
