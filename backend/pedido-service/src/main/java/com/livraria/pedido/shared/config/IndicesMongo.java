package com.livraria.pedido.shared.config;

import static org.springframework.data.domain.Sort.Direction.ASC;
import static org.springframework.data.domain.Sort.Direction.DESC;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.stereotype.Component;

import com.livraria.pedido.devolucao.Devolucao;
import com.livraria.pedido.evento.Evento;
import com.livraria.pedido.pedido.Pedido;
import com.livraria.pedido.saga.MensagemOutbox;

@Component
public class IndicesMongo implements ApplicationRunner {

    private final MongoTemplate mongoTemplate;

    public IndicesMongo(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        criar(Pedido.class, new Index("usuarioId", ASC).on("criadoEm", DESC));

        criar(Evento.class, new Index("pedidoId", ASC).on("criadoEm", DESC));
        criar(Evento.class, new Index("transacaoId", ASC).on("criadoEm", DESC));
        criar(Evento.class, new Index("pedido.usuarioId", ASC).on("criadoEm", DESC));

        criar(Devolucao.class, new Index("pedidoId", ASC).unique());
        criar(Devolucao.class, new Index("usuarioId", ASC).on("solicitadaEm", DESC));

        criar(MensagemOutbox.class, new Index("enviadoEm", ASC).on("criadoEm", ASC).on("_id", ASC));
    }

    private void criar(Class<?> colecao, Index indice) {
        mongoTemplate.indexOps(colecao).createIndex(indice);
    }
}
