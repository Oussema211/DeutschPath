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
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A thematic unit of lessons inside a level. (Named CourseModule to avoid java.lang.Module.) */
@Entity
@Table(name = "modules")
public class CourseModule extends AuditedEntity {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "level_id")
  private CourseLevel level;

  @Column(nullable = false, length = 80)
  private String slug;

  @Column(nullable = false, length = 160)
  private String title;

  @Column(columnDefinition = "text")
  private String description;

  /** {"en": {"field": "…"}, "ar": {…}}; French source text stays in the regular columns. */
  @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
  @Column(nullable = false, columnDefinition = "jsonb")
  private java.util.Map<String, java.util.Map<String, String>> translations = new java.util.HashMap<>();

  @Column(nullable = false)
  private Short position;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  private ContentStatus status = ContentStatus.DRAFT;

  @OneToMany(mappedBy = "module", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("position ASC")
  private List<Lesson> lessons = new ArrayList<>();

  protected CourseModule() {}

  public CourseModule(CourseLevel level, String slug, String title, short position) {
    this.level = level;
    this.slug = slug;
    this.title = title;
    this.position = position;
  }

  public UUID getId() { return id; }
  public CourseLevel getLevel() { return level; }
  public String getSlug() { return slug; }
  public void setSlug(String slug) { this.slug = slug; }
  public String getTitle() { return title; }
  public void setTitle(String title) { this.title = title; }
  public String getDescription() { return description; }
  public void setDescription(String description) { this.description = description; }
  public short getPosition() { return position; }
  public void setPosition(short position) { this.position = position; }
  public ContentStatus getStatus() { return status; }
  public void setStatus(ContentStatus status) { this.status = status; }
  public List<Lesson> getLessons() { return lessons; }

  public java.util.Map<String, java.util.Map<String, String>> getTranslations() {
    return translations;
  }

  public void setTranslations(java.util.Map<String, java.util.Map<String, String>> translations) {
    this.translations = translations == null ? new java.util.HashMap<>() : translations;
  }
}
