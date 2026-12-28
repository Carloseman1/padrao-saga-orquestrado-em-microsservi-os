package com.livraria.pedido.pedido;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;
import org.springframework.data.mongodb.core.convert.NoOpDbRefResolver;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;

import com.livraria.pedido.evento.Evento;

class PedidoNoMongoTest {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 28, 10, 0);

    private final MappingMongoConverter conversor = criarConversor();

    @Test
    void o_token_do_cartao_nao_e_gravado_no_pedido() {
        Document gravado = new Document();
        conversor.write(pedidoNoCartao(), gravado);

        assertThat(gravado).containsEntry("formaPagamento", "CARTAO").doesNotContainKey("cartao");
        assertThat(gravado.toString()).doesNotContain("token-secreto");
    }

    @Test
    void o_token_do_cartao_nao_e_gravado_no_evento() {
        Document gravado = new Document();
        conversor.write(new Evento(pedidoNoCartao(), AGORA), gravado);

        assertThat(gravado.toString()).contains("DOM_CASMURRO").doesNotContain("token-secreto");
    }

    @Test
    void pedido_gravado_volta_sem_o_cartao() {
        Document gravado = new Document();
        conversor.write(pedidoNoCartao(), gravado);

        Pedido lido = conversor.read(Pedido.class, gravado);

        assertThat(lido.getFormaPagamento()).isEqualTo(FormaPagamento.CARTAO);
        assertThat(lido.getCartao()).isNull();
    }

    private static MappingMongoConverter criarConversor() {
        MongoCustomConversions conversoes = new MongoCustomConversions(List.of());
        MongoMappingContext contexto = new MongoMappingContext();
        contexto.setSimpleTypeHolder(conversoes.getSimpleTypeHolder());

        MappingMongoConverter conversor = new MappingMongoConverter(NoOpDbRefResolver.INSTANCE, contexto);
        conversor.setCustomConversions(conversoes);
        conversor.afterPropertiesSet();
        return conversor;
    }

    @Test
    void o_token_do_cartao_nao_aparece_no_to_string() {
        Pedido pedido = pedidoNoCartao();

        assertThat(pedido.toString()).doesNotContain("token-secreto");
        assertThat(pedido.getCartao().toString()).contains("master").doesNotContain("token-secreto");
    }

    private Pedido pedidoNoCartao() {
        return new Pedido(List.of(new ItemPedido(new Livro("DOM_CASMURRO", new BigDecimal("39.90")), 1)), 7L,
                FormaPagamento.CARTAO, new DadosCartao("token-secreto", "master", "credit_card", 1),
                "transacao-1", AGORA);
    }
}
