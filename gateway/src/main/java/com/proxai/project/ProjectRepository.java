package com.proxai.project;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.proxai.security.Role;

/** Projects and their members. */
@Repository
public class ProjectRepository {

    /** The role is that of the user who asked. */
    public record Project(long id, String name, Role role) {
    }

    public record Member(@JsonProperty("user_id") long userId, String email, Role role) {
    }

    private final JdbcClient db;

    public ProjectRepository(JdbcClient db) {
        this.db = db;
    }

    public long create(String name) {
        return db.sql("INSERT INTO projects (name) VALUES (:name) RETURNING id")
                .param("name", name)
                .query(Long.class)
                .single();
    }

    public List<Project> findByUser(long userId) {
        return db.sql("""
                        SELECT p.id, p.name, m.role
                        FROM projects p JOIN project_members m ON m.project_id = p.id
                        WHERE m.user_id = :userId ORDER BY p.id""")
                .param("userId", userId)
                .query(Project.class)
                .list();
    }

    public Optional<Role> findRole(long projectId, long userId) {
        return db.sql("SELECT role FROM project_members WHERE project_id = :projectId AND user_id = :userId")
                .param("projectId", projectId)
                .param("userId", userId)
                .query((row, number) -> Role.valueOf(row.getString("role")))
                .optional();
    }

    public List<Member> findMembers(long projectId) {
        return db.sql("""
                        SELECT u.id AS user_id, u.email, m.role
                        FROM project_members m JOIN users u ON u.id = m.user_id
                        WHERE m.project_id = :projectId ORDER BY m.role DESC, u.email""")
                .param("projectId", projectId)
                .query(Member.class)
                .list();
    }

    /** Does nothing when the user is a member already. */
    public void addMember(long projectId, long userId, Role role) {
        db.sql("""
                        INSERT INTO project_members (project_id, user_id, role) VALUES (:projectId, :userId, :role)
                        ON CONFLICT DO NOTHING""")
                .param("projectId", projectId)
                .param("userId", userId)
                .param("role", role.name())
                .update();
    }

    public void removeMember(long projectId, long userId) {
        db.sql("DELETE FROM project_members WHERE project_id = :projectId AND user_id = :userId")
                .param("projectId", projectId)
                .param("userId", userId)
                .update();
    }
}
