package com.outletparty.senha.repository;

import com.outletparty.senha.model.UsuarioConta;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UsuarioContaRepository extends JpaRepository<UsuarioConta, Long> {
    Optional<UsuarioConta> findByEmailIgnoreCase(String email);
}
