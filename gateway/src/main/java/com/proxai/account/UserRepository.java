package com.proxai.account;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepository {

    public record User(long id, String passwordHash) {
    }

    private final JdbcClient db;

    public UserRepository(JdbcClient db) {
        this.db = db;
    }

    public long create(String email, String passwordHash) {
        return db.sql("INSERT INTO users (email, password_hash) VALUES (LOWER(:email), :passwordHash) RETURNING id")
                .param("email", email)
                .param("passwordHash", passwordHash)
                .query(Long.class)
                .single();
    }

    public Optional<User> findByEmail(String email) {
        return db.sql("SELECT id, password_hash FROM users WHERE email = LOWER(:email)")
                .param("email", email)
                .query(User.class)
                .optional();
    }
}
