package com.livraria.pagamento.mercadopago;

import java.time.LocalDateTime;
import java.util.Objects;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;

@Entity
@Table(name = "mercado_pago_resposta")
@Getter
public class RespostaMercadoPago {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "transacao_id")
    private String transacaoId;

    @Column(name = "ordem_id")
    private String ordemId;

    @Enumerated(EnumType.STRING)
    @Column(name = "operacao", nullable = false)
    private OperacaoMercadoPago operacao;

    @Column(name = "http_status", nullable = false)
    private int httpStatus;

    @Column(name = "status")
    private String status;

    @Column(name = "status_detalhe")
    private String statusDetalhe;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "resposta", columnDefinition = "jsonb")
    private String resposta;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private LocalDateTime criadoEm;

    protected RespostaMercadoPago() {
    }

    public RespostaMercadoPago(String transacaoId, String ordemId, OperacaoMercadoPago operacao, int httpStatus,
                               String status, String statusDetalhe, String resposta, LocalDateTime criadoEm) {
        this.transacaoId = transacaoId;
        this.ordemId = ordemId;
        this.operacao = operacao;
        this.httpStatus = httpStatus;
        this.status = status;
        this.statusDetalhe = statusDetalhe;
        this.resposta = resposta;
        this.criadoEm = criadoEm;
    }

    public boolean mesmaSituacao(RespostaMercadoPago outra) {
        return httpStatus == outra.httpStatus
                && Objects.equals(status, outra.status)
                && Objects.equals(statusDetalhe, outra.statusDetalhe);
    }
}
