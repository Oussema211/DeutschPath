package com.deutschpath.mockexam;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

/**
 * The mock exams, read once from {@code classpath:content/mock-*.json}. They are DeutschPath's own
 * texts in the format of the Goethe B1 and B2 exams (same parts, number of questions and times);
 * they are training material, not official exams.
 */
@Component
public class MockExams {
  public enum Module {
    LESEN, HOEREN, SCHREIBEN, SPRECHEN;

    /** Right or wrong answers; the other two are graded part by part. */
    boolean objective() {
      return this == LESEN || this == HOEREN;
    }
  }

  public record Option(String key, String text) {}

  /** One text or clip. {@code text} is the transcript when there is audio. */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Block(String title, String text, String audio, Map<String, String> voices) {}

  /** {@code options} null: the options of the part apply. {@code answer} and {@code evidence} are hidden until the end. */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Question(String question, int block, List<Option> options, String answer, String evidence) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Part(
      String title, String instructions, List<Option> options, List<Block> blocks, List<Question> questions,
      /* Listening: how often each clip may be played. */
      Integer plays,
      /* Writing and speaking: share of the 100 points, expected length, model answer. */
      Integer points, Integer words, Integer seconds, List<String> model) {}

  public record ExamModule(Module skill, int minutes, List<Part> parts) {}

  public record Exam(String slug, String cefr, Map<String, String> title, List<ExamModule> modules) {
    ExamModule module(Module m) {
      return modules.stream().filter(x -> x.skill() == m).findFirst().orElseThrow();
    }
  }

  private final List<Exam> exams;

  public MockExams(ObjectMapper json) throws IOException {
    List<Exam> list = new ArrayList<>();
    for (Resource r : new PathMatchingResourcePatternResolver().getResources("classpath:content/mock-*.json")) {
      try (InputStream in = r.getInputStream()) {
        list.add(json.readValue(in, Exam.class));
      }
    }
    list.sort(java.util.Comparator.comparing(Exam::slug));
    exams = List.copyOf(list);
  }

  public List<Exam> all() {
    return exams;
  }

  public Optional<Exam> find(String slug) {
    return exams.stream().filter(e -> e.slug().equals(slug)).findFirst();
  }
}
