package com.deutschpath.progress;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface LessonProgressRepository extends JpaRepository<LessonProgress, UUID> {
  Optional<LessonProgress> findByUserIdAndLessonId(UUID userId, UUID lessonId);

  List<LessonProgress> findByUserIdAndLessonIdIn(UUID userId, Collection<UUID> lessonIds);

  List<LessonProgress> findByUserIdOrderByLastActivityAtDesc(UUID userId);

  @Query("select count(p) from LessonProgress p where p.userId = :userId and p.status = 'COMPLETED'")
  long countCompleted(UUID userId);
}
