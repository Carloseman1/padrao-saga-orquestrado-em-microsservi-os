package com.livraria.pedido.devolucao;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import com.livraria.pedido.pedido.Pedido;

import lombok.EqualsAndHashCode;
import lombok.Getter;

@Document(collection = "devolucao")
@Getter
@EqualsAndHashCode(of = "id")
public class Devolucao {

    @Id
    private String id;
    private String pedidoId;
    private String transacaoId;
    private Long usuarioId;
    @Field(targetType = FieldType.DECIMAL128)
    private BigDecimal valor;
    private StatusDevolucao status;
    private LocalDateTime solicitadaEm;
    private LocalDateTime concluidaEm;

    protected Devolucao() {
    }

    public Devolucao(Pedido pedido, BigDecimal valor, LocalDateTime agora) {
        this.pedidoId = pedido.getId();
        this.transacaoId = pedido.getTransacaoId();
        this.usuarioId = pedido.getUsuarioId();
        this.valor = valor;
        this.status = StatusDevolucao.SOLICITADA;
        this.solicitadaEm = agora;
    }

    public void concluir(LocalDateTime agora) {
        this.status = StatusDevolucao.CONCLUIDA;
        this.concluidaEm = agora;
    }
}
