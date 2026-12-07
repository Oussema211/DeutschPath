package com.deutschpath.curriculum;

import com.deutschpath.common.error.ApiException;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The "D" of curriculum CRUD. Deleting a node cascades to everything under it (and, for a course, to
 * certificates), so it is only allowed for content students never had: the node and every descendant
 * must still be DRAFT, and no student may have progress, answers, exam attempts or certificates on it.
 * Anything else is refused with 409 CONTENT_IN_USE, and staff archive it instead (status ARCHIVED).
 */
@Service
@Transactional
public class CurriculumDeletion {

  /** A kind of node: its table, and SQL selecting the levels, modules and lessons of its subtree. */
  enum Node {
    COURSE("courses", "Course",
        "select id from course_levels where course_id = :id",
        "select m.id from modules m join course_levels v on v.id = m.level_id where v.course_id = :id",
        "select l.id from lessons l join modules m on m.id = l.module_id join course_levels v on v.id = m.level_id where v.course_id = :id"),
    LEVEL("course_levels", "Level",
        "select id from course_levels where id = :id",
        "select id from modules where level_id = :id",
        "select l.id from lessons l join modules m on m.id = l.module_id where m.level_id = :id"),
    MODULE("modules", "Module",
        "select null::uuid where false",
        "select id from modules where id = :id",
        "select id from lessons where module_id = :id"),
    LESSON("lessons", "Lesson",
        "select null::uuid where false",
        "select null::uuid where false",
        "select id from lessons where id = :id");

    final String table;
    final String label;
    final String levels;
    final String modules;
    final String lessons;

    Node(String table, String label, String levels, String modules, String lessons) {
      this.table = table;
      this.label = label;
      this.levels = levels;
      this.modules = modules;
      this.lessons = lessons;
    }
  }

  private final NamedParameterJdbcTemplate jdbc;

  public CurriculumDeletion(NamedParameterJdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public void delete(Node node, UUID id) {
    Map<String, Object> p = Map.of("id", id);
    if (count("select count(*) from " + node.table + " where id = :id", p) == 0) throw ApiException.notFound(node.label);

    long notDraft = count(
        """
        select (select count(*) from %s where id = :id and status <> 'DRAFT')
             + (select count(*) from course_levels where id in (%s) and status <> 'DRAFT')
             + (select count(*) from modules where id in (%s) and status <> 'DRAFT')
             + (select count(*) from lessons where id in (%s) and status <> 'DRAFT')
        """.formatted(node.table, node.levels, node.modules, node.lessons),
        p);
    if (notDraft > 0) throw ApiException.conflict("CONTENT_IN_USE", "Only draft content can be deleted. Archive it instead.");

    long studentWork = count(
        """
        select (select count(*) from lesson_progress where lesson_id in (%1$s))
             + (select count(*) from student_answers a join exercises e on e.id = a.exercise_id
                  left join assessments s on s.id = e.assessment_id
                 where e.lesson_id in (%1$s) or s.lesson_id in (%1$s))
             + (select count(*) from assessment_attempts t join assessments s on s.id = t.assessment_id
                 where s.lesson_id in (%1$s))
        """.formatted(node.lessons),
        p);
    if (node == Node.COURSE) studentWork += count("select count(*) from certificates where course_id = :id", p);
    if (studentWork > 0) throw ApiException.conflict("CONTENT_IN_USE", "Students have work on this content. Archive it instead.");

    jdbc.update("delete from " + node.table + " where id = :id", p);
  }

  private long count(String sql, Map<String, Object> p) {
    Long n = jdbc.queryForObject(sql, p, Long.class);
    return n == null ? 0 : n;
  }
}
