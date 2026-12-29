package com.livraria.pedido.devolucao;

import java.util.Optional;

import org.springframework.data.mongodb.repository.MongoRepository;

public interface DevolucaoRepository extends MongoRepository<Devolucao, String> {

    Optional<Devolucao> findByPedidoId(String pedidoId);
}
