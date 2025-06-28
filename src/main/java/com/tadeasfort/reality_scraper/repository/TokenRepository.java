package com.tadeasfort.reality_scraper.repository;

import com.tadeasfort.reality_scraper.model.Token;
import com.tadeasfort.reality_scraper.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface TokenRepository extends JpaRepository<Token, Long> {

    Optional<Token> findByTokenAndType(String token, Token.TokenType type);

    @Query("SELECT t FROM Token t WHERE t.token = ?1 AND t.type = ?2 AND t.usedAt IS NULL AND t.expiresAt > ?3")
    Optional<Token> findValidToken(String token, Token.TokenType type, LocalDateTime now);

    @Modifying
    @Query("DELETE FROM Token t WHERE t.user = ?1 AND t.type = ?2")
    void deleteByUserAndType(User user, Token.TokenType type);

    @Modifying
    @Query("DELETE FROM Token t WHERE t.user = ?1")
    void deleteByUser(User user);

    @Modifying
    @Query("DELETE FROM Token t WHERE t.expiresAt < ?1")
    void deleteExpiredTokens(LocalDateTime now);
}