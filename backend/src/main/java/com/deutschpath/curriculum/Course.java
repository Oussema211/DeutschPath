package com.deutschpath.curriculum;

import com.deutschpath.common.persistence.AuditedEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "courses")
public class Course extends AuditedEntity {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(nullable = false, unique = true, length = 80)
  private String slug;

  @Column(nullable = false, length = 160)
  private String title;

  @Column(columnDefinition = "text")
  private String description;

  @Column(name = "target_language", nullable = false, length = 8)
  private String targetLanguage = "de";

  @Column(name = "instruction_language", nullable = false, length = 8)
  private String instructionLanguage = "fr";

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  private ContentStatus status = ContentStatus.DRAFT;

  @Column(name = "is_sample", nullable = false)
  private boolean sample;

  @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
  @Column(nullable = false, columnDefinition = "jsonb")
  private java.util.Map<String, java.util.Map<String, String>> translations = new java.util.HashMap<>();

  public java.util.Map<String, java.util.Map<String, String>> getTranslations() { return translations; }

  @OneToMany(mappedBy = "course", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("position ASC")
  private List<CourseLevel> levels = new ArrayList<>();

  protected Course() {}

  public Course(String slug, String title) {
    this.slug = slug;
    this.title = title;
  }

  public UUID getId() { return id; }
  public String getSlug() { return slug; }
  public void setSlug(String slug) { this.slug = slug; }
  public String getTitle() { return title; }
  public void setTitle(String title) { this.title = title; }
  public String getDescription() { return description; }
  public void setDescription(String description) { this.description = description; }
  public ContentStatus getStatus() { return status; }
  public void setStatus(ContentStatus status) { this.status = status; }
  public boolean isSample() { return sample; }
  public void setSample(boolean sample) { this.sample = sample; }
  public String getInstructionLanguage() { return instructionLanguage; }
  public List<CourseLevel> getLevels() { return levels; }
}
