package com.deutschpath.exercise;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface ExerciseRepository extends JpaRepository<Exercise, UUID> {
  @Query("select distinct e from Exercise e left join fetch e.options left join fetch e.passage where e.lessonId = :lessonId order by e.position")
  List<Exercise> findPracticeByLesson(UUID lessonId);

  @Query("select distinct e from Exercise e left join fetch e.options left join fetch e.passage where e.assessmentId = :assessmentId order by e.position")
  List<Exercise> findByAssessment(UUID assessmentId);

  @Query("select distinct e from Exercise e left join fetch e.options left join fetch e.passage where e.id in :ids")
  List<Exercise> findWithDetails(Collection<UUID> ids);

  /**
   * Practice questions of completed lessons that are due again: last answer wrong (always), right
   * (after 3, 10, 30, then 90 days, by right answers in a row) or never answered, in that order and
   * alternating between lessons. Free texts are left out: each one would cost an AI correction.
   */
  @Query(
      value =
          """
          with seen as (
            select e.id, e.lesson_id, e.position, l.result, l.created_at,
                   (select count(*) from student_answers a
                     where a.user_id = :userId and a.exercise_id = e.id and a.result = 'CORRECT'
                       and a.created_at > coalesce((select max(w.created_at) from student_answers w
                             where w.user_id = :userId and w.exercise_id = e.id and w.result <> 'CORRECT'), '-infinity')) as streak
            from exercises e
            join lesson_progress p on p.lesson_id = e.lesson_id and p.user_id = :userId and p.status = 'COMPLETED'
            join lessons le on le.id = e.lesson_id and le.status = 'PUBLISHED'
            left join lateral (select a.result, a.created_at from student_answers a
                               where a.user_id = :userId and a.exercise_id = e.id
                               order by a.created_at desc limit 1) l on true
            where e.type <> 'SHORT_ANSWER'
          ), due as (
            select id, lesson_id, position, created_at,
                   case when result is null then 2 when result = 'CORRECT' then 1 else 0 end as priority
            from seen
            where result is null or result <> 'CORRECT'
               or created_at <= cast(:now as timestamptz)
                    - make_interval(days => case streak when 1 then 3 when 2 then 10 when 3 then 30 else 90 end)
          )
          select cast(id as varchar) as id, count(*) over () as total from due
          order by priority,
                   row_number() over (partition by priority, lesson_id order by created_at, position),
                   created_at, lesson_id
          limit :max
          """,
      nativeQuery = true)
  List<Object[]> findDueForReview(UUID userId, java.time.Instant now, int max);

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
