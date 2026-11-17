package com.deutschpath.exercise;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface ExerciseRepository extends JpaRepository<Exercise, UUID> {
  @Query("select distinct e from Exercise e left join fetch e.options where e.lessonId = :lessonId order by e.position")
  List<Exercise> findPracticeByLesson(UUID lessonId);

  @Query("select distinct e from Exercise e left join fetch e.options where e.assessmentId = :assessmentId order by e.position")
  List<Exercise> findByAssessment(UUID assessmentId);

  @Query("select count(e) from Exercise e where e.lessonId = :lessonId")
  int countPractice(UUID lessonId);

  @Query("select count(e) from Exercise e where e.assessmentId = :assessmentId")
  int countByAssessment(UUID assessmentId);
}

interface AssessmentRepository extends JpaRepository<Assessment, UUID> {
  Optional<Assessment> findByLessonId(UUID lessonId);
}

interface AssessmentAttemptRepository extends JpaRepository<AssessmentAttempt, UUID> {
  int countByUserIdAndAssessmentId(UUID userId, UUID assessmentId);

  @Query("select max(a.scorePercent) from AssessmentAttempt a where a.userId = :userId and a.assessmentId = :assessmentId")
  Short bestScore(UUID userId, UUID assessmentId);

  @Query("select count(a) > 0 from AssessmentAttempt a where a.userId = :userId and a.assessmentId = :assessmentId and a.passed = true")
  boolean hasPassed(UUID userId, UUID assessmentId);

  List<AssessmentAttempt> findByUserIdOrderBySubmittedAtDesc(UUID userId, Pageable page);
}

interface StudentAnswerRepository extends JpaRepository<StudentAnswer, UUID> {
  boolean existsByExerciseId(UUID exerciseId);

  @Query("select count(distinct a.exerciseId) from StudentAnswer a where a.userId = :userId and a.exerciseId in :exerciseIds")
  int countDistinctAnswered(UUID userId, Collection<UUID> exerciseIds);

  /** Latest answer per exercise for one student (PostgreSQL DISTINCT ON). */
  @Query(
      value =
          """
          select distinct on (exercise_id) * from student_answers
          where user_id = :userId and exercise_id in (:exerciseIds)
          order by exercise_id, created_at desc
          """,
      nativeQuery = true)
  List<StudentAnswer> latestPerExercise(UUID userId, Collection<UUID> exerciseIds);

  @Query("select a.createdAt from StudentAnswer a where a.userId = :userId and a.createdAt >= :since")
  List<java.time.Instant> activityTimestamps(UUID userId, java.time.Instant since);
}
