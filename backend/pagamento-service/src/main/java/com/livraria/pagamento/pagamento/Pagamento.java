package com.livraria.pagamento.pagamento;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;

import com.livraria.pagamento.pagamento.exceptions.ValorMinimoNaoAtingidoException;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Entity
@Table(name = "pagamento")
@Data
@EqualsAndHashCode(of = "id")
public class Pagamento {

    private static final BigDecimal VALOR_MINIMO = new BigDecimal("0.10");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "pedido_id", nullable = false)
    private String pedidoId;

    @Column(name = "transacao_id", nullable = false)
    private String transacaoId;

    @Column(name = "quantidade_total", nullable = false)
    private int quantidadeTotal;

    @Column(name = "valor_total", nullable = false, precision = 10, scale = 2)
    private BigDecimal valorTotal;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private StatusPagamento status;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private LocalDateTime criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private LocalDateTime atualizadoEm;

    @Column(name = "usuario_id")
    private Long usuarioId;

    @Enumerated(EnumType.STRING)
    @Column(name = "forma")
    private FormaPagamento forma;

    @Column(name = "mp_ordem_id")
    private String mpOrdemId;

    @Column(name = "mp_pagamento_id")
    private String mpPagamentoId;

    @Column(name = "status_detalhe")
    private String statusDetalhe;

    @Column(name = "parcelas")
    private Integer parcelas;

    @Column(name = "valor_parcela", precision = 10, scale = 2)
    private BigDecimal valorParcela;

    @Column(name = "valor_pago", precision = 10, scale = 2)
    private BigDecimal valorPago;

    @Column(name = "pix_copia_e_cola")
    private String pixCopiaECola;

    @ToString.Exclude
    @Column(name = "pix_qr_base64")
    private String pixQrBase64;

    @Column(name = "pix_link")
    private String pixLink;

    @Column(name = "expira_em")
    private Instant expiraEm;

    @ToString.Exclude
    @Column(name = "evento_pendente")
    private String eventoPendente;

    @Version
    @Column(name = "versao", nullable = false)
    private Long versao;

    protected Pagamento() {
    }

    public Pagamento(String pedidoId, String transacaoId, int quantidadeTotal, BigDecimal valorTotal,
                     LocalDateTime agora) {
        this.pedidoId = pedidoId;
        this.transacaoId = transacaoId;
        this.quantidadeTotal = quantidadeTotal;
        this.valorTotal = valorTotal;
        this.status = StatusPagamento.PENDENTE;
        this.criadoEm = agora;
        this.atualizadoEm = agora;
    }

    public void exigirValorMinimo() {
        if (valorTotal.compareTo(VALOR_MINIMO) < 0) {
            throw new ValorMinimoNaoAtingidoException();
        }
    }

    public void aprovar(LocalDateTime agora) {
        this.status = StatusPagamento.APROVADO;
        this.eventoPendente = null;
        this.atualizadoEm = agora;
    }

    public void recusar(LocalDateTime agora) {
        this.status = StatusPagamento.RECUSADO;
        this.eventoPendente = null;
        this.atualizadoEm = agora;
    }

    public boolean foiRecusado() {
        return status == StatusPagamento.RECUSADO || status == StatusPagamento.EXPIRADO;
    }

    public void solicitarEstorno(LocalDateTime agora) {
        this.status = StatusPagamento.ESTORNO_PENDENTE;
        this.atualizadoEm = agora;
    }

    public void estornar(LocalDateTime agora) {
        this.status = StatusPagamento.ESTORNADO;
        this.atualizadoEm = agora;
    }

    public void identificarComprador(Long usuarioId, FormaPagamento forma) {
        this.usuarioId = usuarioId;
        this.forma = forma;
    }

    public void registrarOrdem(String mpOrdemId, String mpPagamentoId, String statusDetalhe) {
        this.mpOrdemId = mpOrdemId;
        this.mpPagamentoId = mpPagamentoId;
        this.statusDetalhe = statusDetalhe;
    }

    public void registrarValores(Integer parcelas, BigDecimal valorParcela, BigDecimal valorPago) {
        this.parcelas = parcelas;
        this.valorParcela = valorParcela;
        this.valorPago = valorPago;
    }

    public void registrarPix(String copiaECola, String qrBase64, String link, Instant expiraEm) {
        this.pixCopiaECola = copiaECola;
        this.pixQrBase64 = qrBase64;
        this.pixLink = link;
        this.expiraEm = expiraEm;
    }

    public void aguardar(String eventoPendente, LocalDateTime agora) {
        this.status = StatusPagamento.AGUARDANDO_PAGAMENTO;
        this.eventoPendente = eventoPendente;
        this.atualizadoEm = agora;
    }

    public void expirar(LocalDateTime agora) {
        this.status = StatusPagamento.EXPIRADO;
        this.eventoPendente = null;
        this.atualizadoEm = agora;
    }

    public boolean estornoJaIniciado() {
        return status == StatusPagamento.ESTORNO_PENDENTE || status == StatusPagamento.ESTORNADO;
    }

    public boolean pixVencido(Instant agora) {
        return forma == FormaPagamento.PIX && expiraEm != null && !agora.isBefore(expiraEm);
    }

    public boolean estaAguardando() {
        return status == StatusPagamento.AGUARDANDO_PAGAMENTO;
    }
}
