package com.stockroom.repository;

import com.stockroom.model.IssueRequest;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface IssueRequestRepository extends JpaRepository<IssueRequest, Long> {
  List<IssueRequest> findAllByOrderByIdAsc();

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT r FROM IssueRequest r WHERE r.id = :id")
  Optional<IssueRequest> findByIdForUpdate(@Param("id") Long id);
}
