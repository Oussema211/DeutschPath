package com.deutschpath.content;

import static org.assertj.core.api.Assertions.assertThat;

import com.deutschpath.support.IntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Imports the real content pack into PostgreSQL, so every database constraint (lengths, enums,
 * checks) is exercised: the structural ContentPackTest cannot see those. Runs in a transaction that
 * is rolled back, so the other integration tests keep their small sample course.
 */
class ContentImportIT extends IntegrationTest {
  @Autowired ContentImporter importer;
  @Autowired JdbcTemplate jdbc;
  @Autowired PlatformTransactionManager txManager;

  @Test
  void theWholePackImportsFromA0ToB2WithAnExamPerLevel() {
    new TransactionTemplate(txManager).executeWithoutResult(status -> {
      try {
        ContentImporter.Stats stats = importer.importNow();
        assertThat(stats).isNotNull();
        assertThat(stats.levels).isEqualTo(5);

        List<Map<String, Object>> levels = jdbc.queryForList(
            """
            select l.cefr_code, l.position,
                   count(le.id) as lessons,
                   count(le.id) filter (where le.kind = 'EXAM') as exams
            from courses c
            join course_levels l on l.course_id = c.id
            join modules m on m.level_id = l.id
            join lessons le on le.module_id = m.id
            where c.slug = 'allemand-a0-b2' and le.status = 'PUBLISHED'
            group by l.cefr_code, l.position
            order by l.position
            """);
        assertThat(levels).extracting(r -> r.get("cefr_code")).containsExactly("A0", "A1", "A2", "B1", "B2");
        for (Map<String, Object> l : levels) {
          assertThat(((Number) l.get("exams")).intValue()).as("exam in %s", l.get("cefr_code")).isEqualTo(1);
        }
        for (String cefr : List.of("A2", "B1", "B2")) {
          Number lessons = (Number) levels.stream().filter(r -> cefr.equals(r.get("cefr_code"))).findFirst()
              .orElseThrow().get("lessons");
          assertThat(lessons.intValue()).as("lessons in %s", cefr).isGreaterThanOrEqualTo(19);
        }

        // Every lesson has a check, and each level's vocabulary was imported.
        Integer withoutAssessment = jdbc.queryForObject(
            """
            select count(*) from lessons le
            join modules m on m.id = le.module_id join course_levels l on l.id = m.level_id
            join courses c on c.id = l.course_id
            where c.slug = 'allemand-a0-b2' and not exists (select 1 from assessments a where a.lesson_id = le.id)
            """,
            Integer.class);
        assertThat(withoutAssessment).isZero();
        Integer b2Words = jdbc.queryForObject("select count(*) from vocabulary_items where cefr_level = 'B2'", Integer.class);
        assertThat(b2Words).isGreaterThan(50);

        Integer withoutLink = jdbc.queryForObject(
            """
            select count(*) from lessons le
            join modules m on m.id = le.module_id join course_levels l on l.id = m.level_id
            join courses c on c.id = l.course_id
            where c.slug = 'allemand-a0-b2' and le.status = 'PUBLISHED'
              and not exists (select 1 from lesson_resources r where r.lesson_id = le.id and r.type = 'LINK')
            """,
            Integer.class);
        assertThat(withoutLink).isZero();
        String englishUrl = jdbc.queryForObject(
            """
            select min(r.translations -> 'en' ->> 'url') from lesson_resources r
            join lessons le on le.id = r.lesson_id where le.slug = 'passif-present' and r.provider = 'Lingolia'
            """,
            String.class);
        assertThat(englishUrl).isEqualTo("https://deutsch.lingolia.com/en/grammar/verbs/passive");

        // Listening and reading: practice in lessons, part of the check in exams.
        Integer listening = jdbc.queryForObject(
            """
            select count(*) from exercises x join lesson_passages p on p.id = x.passage_id
            join lessons le on le.id = p.lesson_id
            where p.kind = 'LISTENING' and x.skill = 'LISTENING' and x.objective_id is null
              and (le.kind = 'EXAM') = (x.assessment_id is not null)
            """,
            Integer.class);
        assertThat(listening).isGreaterThanOrEqualTo(50);

        // Re-importing the same pack changes nothing (idempotent, checksums).
        ContentImporter.Stats again = importer.importNow();
        assertThat(again.updated).isZero();
      } catch (java.io.IOException e) {
        throw new IllegalStateException(e);
      } finally {
        status.setRollbackOnly();
      }
    });
  }
}
