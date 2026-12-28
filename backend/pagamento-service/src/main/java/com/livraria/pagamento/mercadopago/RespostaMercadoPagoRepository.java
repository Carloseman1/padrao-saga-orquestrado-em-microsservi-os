package com.livraria.pagamento.mercadopago;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RespostaMercadoPagoRepository extends JpaRepository<RespostaMercadoPago, Long> {

    Optional<RespostaMercadoPago> findFirstByOrdemIdOrderByIdDesc(String ordemId);
}
