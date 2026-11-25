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

/** A CEFR level inside a course (A0, A1 … B2). Adding B1 later = adding a row. */
@Entity
@Table(name = "course_levels")
public class CourseLevel extends AuditedEntity {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "course_id")
  private Course course;

  @Column(name = "cefr_code", nullable = false, length = 4)
  private String cefrCode;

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

  @OneToMany(mappedBy = "level", cascade = CascadeType.ALL, orphanRemoval = true)
  @OrderBy("position ASC")
  private List<CourseModule> modules = new ArrayList<>();

  protected CourseLevel() {}

  public CourseLevel(Course course, String cefrCode, String title, short position) {
    this.course = course;
    this.cefrCode = cefrCode;
    this.title = title;
    this.position = position;
  }

  public UUID getId() { return id; }
  public Course getCourse() { return course; }
  public String getCefrCode() { return cefrCode; }
  public String getTitle() { return title; }
  public void setTitle(String title) { this.title = title; }
  public String getDescription() { return description; }
  public void setDescription(String description) { this.description = description; }
  public short getPosition() { return position; }
  public void setPosition(short position) { this.position = position; }
  public ContentStatus getStatus() { return status; }
  public void setStatus(ContentStatus status) { this.status = status; }
  public List<CourseModule> getModules() { return modules; }

  public java.util.Map<String, java.util.Map<String, String>> getTranslations() {
    return translations;
  }

  public void setTranslations(java.util.Map<String, java.util.Map<String, String>> translations) {
    this.translations = translations == null ? new java.util.HashMap<>() : translations;
  }
}
