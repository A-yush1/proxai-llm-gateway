package com.proxai.project;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.proxai.security.Caller;
import com.proxai.security.Role;

@Repository
public class ApiKeyRepository {

    /** What we can show about a key later. The key itself is not saved. */
    public record ApiKey(long id, String name, @JsonProperty("created_at") Instant createdAt) {
    }

    private final JdbcClient db;

    public ApiKeyRepository(JdbcClient db) {
        this.db = db;
    }

    public void save(long projectId, String name, String keyHash) {
        db.sql("INSERT INTO api_keys (project_id, name, key_hash) VALUES (:projectId, :name, :keyHash)")
                .param("projectId", projectId)
                .param("name", name)
                .param("keyHash", keyHash)
                .update();
    }

    public Optional<Caller> findActiveByHash(String keyHash) {
        return db.sql("SELECT id, project_id, name FROM api_keys WHERE key_hash = :keyHash AND active")
                .param("keyHash", keyHash)
                .query((row, number) -> new Caller(row.getLong("project_id"), Role.APP, "key:" + row.getLong("id"),
                        row.getString("name")))
                .optional();
    }

    public List<ApiKey> findActiveByProject(long projectId) {
        return db.sql("SELECT id, name, created_at FROM api_keys WHERE project_id = :projectId AND active ORDER BY id")
                .param("projectId", projectId)
                .query(ApiKey.class)
                .list();
    }

    /** Returns false when this project has no such key. */
    public boolean revoke(long projectId, long id) {
        return db.sql("UPDATE api_keys SET active = FALSE WHERE id = :id AND project_id = :projectId AND active")
                .param("id", id)
                .param("projectId", projectId)
                .update() == 1;
    }
}
