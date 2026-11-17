package com.deutschpath.progress;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface StudentSkillRepository extends JpaRepository<StudentSkill, StudentSkillId> {
  List<StudentSkill> findByUserId(UUID userId);
}

interface StudentErrorRepository extends JpaRepository<StudentError, UUID> {
  Optional<StudentError> findByUserIdAndErrorTag(UUID userId, String errorTag);

  @Query("select e from StudentError e where e.userId = :userId and e.resolvedAt is null order by e.occurrences desc, e.lastSeenAt desc")
  List<StudentError> findOpen(UUID userId);
}

interface StudentAchievementRepository extends JpaRepository<StudentAchievement, UUID> {
  boolean existsByUserIdAndCode(UUID userId, String code);

  List<StudentAchievement> findByUserIdOrderByUnlockedAtDesc(UUID userId);
}
