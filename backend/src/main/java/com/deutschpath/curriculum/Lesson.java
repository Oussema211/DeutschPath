package com.deutschpath.curriculum;

import com.deutschpath.common.persistence.AuditedEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "lessons")
public class Lesson extends AuditedEntity {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "module_id")
  private CourseModule module;

  @Column(nullable = false, length = 80)
  private String slug;

  @Column(nullable = false, length = 160)
  private String title;

  @Column(length = 500)
  private String summary;

  @Column(columnDefinition = "text")
  private String explanation;

  @Column(nullable = false, length = 16)
  private String kind = "LESSON";

  @Column(name = "content_source", length = 40)
  private String contentSource;

  @Column(name = "content_checksum", length = 64)
  private String contentChecksum;

  /** {"en": {"field": "…"}, "ar": {…}}; French source text stays in the regular columns. */
  @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
  @Column(nullable = false, columnDefinition = "jsonb")
  private java.util.Map<String, java.util.Map<String, String>> translations = new java.util.HashMap<>();

  @Column(name = "estimated_minutes", nullable = false)
  private Short estimatedMinutes;

  @Column(nullable = false)
  private Short position;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  private ContentStatus status = ContentStatus.DRAFT;

  @Enumerated(EnumType.STRING)
  @Column(name = "completion_rule", nullable = false, length = 24)
  private CompletionRule completionRule = CompletionRule.ASSESSMENT_PASSED;

  @Column(name = "is_sample", nullable = false)
  private boolean sample;

  @ManyToMany
  @JoinTable(
      name = "lesson_prerequisites",
      joinColumns = @JoinColumn(name = "lesson_id"),
      inverseJoinColumns = @JoinColumn(name = "prerequisite_id"))
  private Set<Lesson> prerequisites = new HashSet<>();

  @OneToMany(mappedBy = "lesson", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("position ASC")
  private List<LessonObjective> objectives = new ArrayList<>();

  @OneToMany(mappedBy = "lesson", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("position ASC")
  private List<LessonResource> resources = new ArrayList<>();

  @OneToMany(mappedBy = "lesson", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("position ASC")
  private List<LessonExample> examples = new ArrayList<>();

  protected Lesson() {}

  public Lesson(CourseModule module, String slug, String title, short estimatedMinutes, short position) {
    this.module = module;
    this.slug = slug;
    this.title = title;
    this.estimatedMinutes = estimatedMinutes;
    this.position = position;
  }

  public UUID getId() { return id; }
  public CourseModule getModule() { return module; }
  public String getSlug() { return slug; }
  public void setSlug(String slug) { this.slug = slug; }
  public String getTitle() { return title; }
  public void setTitle(String title) { this.title = title; }
  public String getSummary() { return summary; }
  public void setSummary(String summary) { this.summary = summary; }
  public String getExplanation() { return explanation; }
  public void setExplanation(String explanation) { this.explanation = explanation; }
  public short getEstimatedMinutes() { return estimatedMinutes; }
  public void setEstimatedMinutes(short m) { this.estimatedMinutes = m; }
  public short getPosition() { return position; }
  public void setPosition(short position) { this.position = position; }
  public ContentStatus getStatus() { return status; }
  public void setStatus(ContentStatus status) { this.status = status; }
  public CompletionRule getCompletionRule() { return completionRule; }
  public void setCompletionRule(CompletionRule rule) { this.completionRule = rule; }
  public boolean isSample() { return sample; }
  public void setSample(boolean sample) { this.sample = sample; }
  public Set<Lesson> getPrerequisites() { return prerequisites; }
  public List<LessonObjective> getObjectives() { return objectives; }
  public List<LessonResource> getResources() { return resources; }
  public List<LessonExample> getExamples() { return examples; }

  /** Visible to students only if the lesson and all its ancestors are published. */
  public boolean isPubliclyVisible() {
    return status == ContentStatus.PUBLISHED
        && module.getStatus() == ContentStatus.PUBLISHED
        && module.getLevel().getStatus() == ContentStatus.PUBLISHED
        && module.getLevel().getCourse().getStatus() == ContentStatus.PUBLISHED;
  }

  public java.util.Map<String, java.util.Map<String, String>> getTranslations() {
    return translations;
  }

  public void setTranslations(java.util.Map<String, java.util.Map<String, String>> translations) {
    this.translations = translations == null ? new java.util.HashMap<>() : translations;
  }

  public String getKind() {
    return kind;
  }

  public void setKind(String kind) {
    this.kind = kind;
  }

  public String getContentSource() {
    return contentSource;
  }

  public void setContentSource(String contentSource) {
    this.contentSource = contentSource;
  }

  public String getContentChecksum() {
    return contentChecksum;
  }

  public void setContentChecksum(String contentChecksum) {
    this.contentChecksum = contentChecksum;
  }
}
