package io.digisic.bank.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import io.digisic.bank.model.FxRate;

public interface FxRateRepository extends JpaRepository<FxRate, String> {
}
