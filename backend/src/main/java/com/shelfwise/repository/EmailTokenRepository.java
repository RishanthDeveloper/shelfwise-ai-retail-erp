package com.shelfwise.repository;

import com.shelfwise.model.EmailToken;
import com.shelfwise.model.EmailToken.TokenType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface EmailTokenRepository extends JpaRepository<EmailToken, Long> {
    Optional<EmailToken> findByTokenHashAndType(String tokenHash, TokenType type);
}
