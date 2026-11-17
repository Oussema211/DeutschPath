package com.deutschpath;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.deutschpath.support.IntegrationTest;
import java.util.List;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** Migrations apply cleanly from an empty database; schema rules are enforced by PostgreSQL. */
class MigrationIT extends IntegrationTest {
  @Autowired DataSource dataSource;
  @Autowired JdbcTemplate jdbc;

  static final List<String> REQUIRED_TABLES =
      List.of(
          "users", "student_profiles", "roles", "user_roles", "refresh_tokens", "courses",
          "course_levels", "modules", "lessons", "lesson_prerequisites", "lesson_objectives",
          "lesson_resources", "lesson_examples", "exercises", "exercise_options", "assessments",
          "assessment_attempts", "student_answers", "lesson_progress", "student_skills",
          "student_errors", "vocabulary_items", "vocabulary_reviews", "tutor_conversations",
          "tutor_messages", "tutor_usage_daily", "revision_sessions", "student_achievements",
          "notifications");

  @Test
  void allTablesExist() {
    List<String> tables =
        jdbc.queryForList(
            "select table_name from information_schema.tables where table_schema = 'public'",
            String.class);
    assertThat(tables).containsAll(REQUIRED_TABLES);
  }

  @Test
  void productionMigrationsContainNoSampleContentButDoSeedRoles() {
    jdbc.execute("drop schema if exists prod_check cascade"); // scratch schema, clean slate
    Flyway prodOnly =
        Flyway.configure()
            .dataSource(dataSource)
            .schemas("prod_check")
            .createSchemas(true)
            .locations("classpath:db/migration")
            .load();
    prodOnly.migrate();

    assertThat(jdbc.queryForObject("select count(*) from prod_check.courses", Integer.class)).isZero();
    assertThat(jdbc.queryForObject("select count(*) from prod_check.lessons", Integer.class)).isZero();
    assertThat(jdbc.queryForList("select name from prod_check.roles order by id", String.class))
        .containsExactly("STUDENT", "TEACHER", "ADMIN");
  }

  @Test
  void devSeedIsFlaggedAsSample() {
    // Every lesson of the seeded course is flagged (other tests may add real, non-sample content).
    Integer nonSample =
        jdbc.queryForObject(
            """
            select count(*) from lessons l join modules m on m.id = l.module_id
            join course_levels lv on lv.id = m.level_id
            where lv.course_id = '10000000-0000-4000-8000-000000000001' and l.is_sample = false
            """,
            Integer.class);
    Integer sample =
        jdbc.queryForObject("select count(*) from lessons where is_sample = true", Integer.class);
    assertThat(nonSample).isZero();
    assertThat(sample).isEqualTo(5);
    assertThat(jdbc.queryForObject("select count(*) from vocabulary_items where is_sample = false", Integer.class))
        .isZero();
  }

  @Test
  void everySeededSentenceOrderAndMatchingExerciseHasOptions() {
    Integer orphan =
        jdbc.queryForObject(
            """
            select count(*) from exercises e
            where e.type in ('MULTIPLE_CHOICE','TRUE_FALSE','SENTENCE_ORDER','MATCHING')
              and not exists (select 1 from exercise_options o where o.exercise_id = e.id)
            """,
            Integer.class);
    assertThat(orphan).isZero();
  }

  @Test
  void emailIsUniqueCaseInsensitively() {
    jdbc.update("insert into users (email, password_hash) values ('Case@Test.tn', 'x')");
    assertThatThrownBy(
            () -> jdbc.update("insert into users (email, password_hash) values ('case@test.tn', 'x')"))
        .isInstanceOf(DataIntegrityViolationException.class);
    jdbc.update("delete from users where lower(email) = 'case@test.tn'");
  }

  @Test
  void exerciseMustBelongToExactlyOneOwner() {
    assertThatThrownBy(
            () ->
                jdbc.update(
                    "insert into exercises (type, prompt, skill, position) values ('MULTIPLE_CHOICE','x','GRAMMAR',1)"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void lessonCannotRequireItself() {
    assertThatThrownBy(
            () ->
                jdbc.update(
                    "insert into lesson_prerequisites values ('40000000-0000-4000-8000-000000000001','40000000-0000-4000-8000-000000000001')"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void resourceUrlsMustBeHttps() {
    assertThatThrownBy(
            () ->
                jdbc.update(
                    "insert into lesson_resources (lesson_id, type, title, url, position) values ('40000000-0000-4000-8000-000000000001','VIDEO','v','http://insecure',1)"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
