package com.livraria.pagamento.pagamento;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PagamentoRepository extends JpaRepository<Pagamento, Long> {

    boolean existsByPedidoIdAndTransacaoId(String pedidoId, String transacaoId);

    Optional<Pagamento> findByPedidoIdAndTransacaoId(String pedidoId, String transacaoId);

    List<Pagamento> findAllByStatusAndMpOrdemIdIsNotNullOrderByCriadoEmAsc(StatusPagamento status);

    Optional<Pagamento> findFirstByPedidoIdAndUsuarioIdOrderByCriadoEmDesc(String pedidoId, Long usuarioId);
}
