package com.livraria.usuario.entrega;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface EnderecoEntregaRepository extends JpaRepository<EnderecoEntrega, Long> {

    List<EnderecoEntrega> findAllByUsuarioIdOrderByCriadoEmAsc(Long usuarioId);

    Optional<EnderecoEntrega> findByIdAndUsuarioId(Long id, Long usuarioId);

    long countByUsuarioId(Long usuarioId);
}
