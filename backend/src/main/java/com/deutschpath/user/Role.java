package com.deutschpath.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;

/** Reference data seeded by V1: STUDENT, TEACHER, ADMIN. */
@Entity
@Table(name = "roles")
public class Role {
  public static final String STUDENT = "STUDENT";
  public static final String TEACHER = "TEACHER";
  public static final String ADMIN = "ADMIN";

  @Id private Short id;

  @Column(nullable = false, unique = true, length = 32)
  private String name;

  protected Role() {}

  public Short getId() {
    return id;
  }

  public String getName() {
    return name;
  }

  @Override
  public boolean equals(Object o) {
    return o instanceof Role r && Objects.equals(id, r.id);
  }

  @Override
  public int hashCode() {
    return Objects.hashCode(id);
  }
}
