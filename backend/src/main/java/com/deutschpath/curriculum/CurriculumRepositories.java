package com.deutschpath.curriculum;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface CourseRepository extends JpaRepository<Course, UUID> {
  @Query("select c from Course c where c.status = 'PUBLISHED' order by c.createdAt asc")
  List<Course> findPublished();

  @Query("select c from Course c where c.id = :id and c.status = 'PUBLISHED'")
  Optional<Course> findPublished(UUID id);

  Optional<Course> findBySlug(String slug);
}

interface CourseLevelRepository extends JpaRepository<CourseLevel, UUID> {
  @Query(
      "select l from CourseLevel l where l.course.id = :courseId and l.status = 'PUBLISHED' order by l.position")
  List<CourseLevel> findPublishedByCourse(UUID courseId);
}

interface CourseModuleRepository extends JpaRepository<CourseModule, UUID> {
  @Query(
      """
      select m from CourseModule m join fetch m.level lv
      where lv.course.id = :courseId and m.status = 'PUBLISHED' and lv.status = 'PUBLISHED'
      order by lv.position, m.position
      """)
  List<CourseModule> findPublishedByCourse(UUID courseId);
}

interface LessonRepository extends JpaRepository<Lesson, UUID> {
  @Query(
      """
      select l from Lesson l join fetch l.module m join fetch m.level lv
      where lv.course.id = :courseId
        and l.status = 'PUBLISHED' and m.status = 'PUBLISHED' and lv.status = 'PUBLISHED'
      order by lv.position, m.position, l.position
      """)
  List<Lesson> findPublishedByCourse(UUID courseId);

  @Query("select l.id, p.id from Lesson l join l.prerequisites p where l.id in :ids")
  List<Object[]> findPrerequisitePairs(Collection<UUID> ids);

  @Query(
      """
      select l from Lesson l join fetch l.module m join fetch m.level lv join fetch lv.course c
      where l.id = :id
      """)
  Optional<Lesson> findWithAncestors(UUID id);

  @Query("select m.level.course.id from CourseModule m where m.id = :moduleId")
  Optional<UUID> findCourseIdOfModule(UUID moduleId);
}
