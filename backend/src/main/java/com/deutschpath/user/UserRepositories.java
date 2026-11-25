package com.deutschpath.user;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface UserRepository extends JpaRepository<User, UUID> {
  @Query(
      """
      select u from User u join u.roles r
      where r.name = 'STUDENT'
        and (:q = '' or lower(u.email) like concat('%', :q, '%')
             or exists (select 1 from StudentProfile p where p.userId = u.id and lower(p.displayName) like concat('%', :q, '%')))
      order by u.createdAt desc
      """)
  org.springframework.data.domain.Page<User> searchStudents(String q, org.springframework.data.domain.Pageable page);

  @Query("select u from User u where lower(u.email) = lower(:email)")
  Optional<User> findByEmailIgnoreCase(String email);

  Optional<User> findByGoogleSubject(String googleSubject);

  @Query("select count(u) > 0 from User u where lower(u.email) = lower(:email)")
  boolean existsByEmailIgnoreCase(String email);
}

interface RoleRepository extends JpaRepository<Role, Short> {
  Optional<Role> findByName(String name);
}

interface StudentProfileRepository extends JpaRepository<StudentProfile, UUID> {}
