package com.vns.healthcare.repository;

import com.vns.healthcare.entity.ServiceAgreementSigningToken;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ServiceAgreementSigningTokenRepository
        extends JpaRepository<ServiceAgreementSigningToken, Long> {

    @EntityGraph(attributePaths = {"customer", "document"})
    Optional<ServiceAgreementSigningToken> findByToken(String token);
}
