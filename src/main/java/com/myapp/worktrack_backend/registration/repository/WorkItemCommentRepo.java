package com.myapp.worktrack_backend.registration.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.myapp.worktrack_backend.registration.entity.WorkItemComment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface WorkItemCommentRepo extends JpaRepository<WorkItemComment, Long> {

    // By id, because several comments can carry the same second
    @Query(value = "SELECT c FROM WorkItemComment c JOIN FETCH c.author WHERE c.workItem.id = :workItemId AND c.isDeleted = false ORDER BY c.id",
            countQuery = "SELECT COUNT(c) FROM WorkItemComment c WHERE c.workItem.id = :workItemId AND c.isDeleted = false")
    Page<WorkItemComment> findByWorkItemIdAndIsDeletedFalseOrderByCreatedAtAsc(@Param("workItemId") Long workItemId, Pageable pageable);

    Optional<WorkItemComment> findByIdAndWorkItemId(Long id, Long workItemId);
}
