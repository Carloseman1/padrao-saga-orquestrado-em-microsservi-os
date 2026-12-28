package com.livraria.pagamento.pagamento.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.livraria.pagamento.pagamento.FormaPagamento;
import com.livraria.pagamento.pagamento.Pagamento;
import com.livraria.pagamento.pagamento.StatusPagamento;

public record PagamentoResponse(String pedidoId, String transacaoId, FormaPagamento forma, StatusPagamento status,
                                BigDecimal valorTotal, Integer parcelas, BigDecimal valorParcela,
                                BigDecimal valorPago, String pixCopiaECola, String pixQrBase64, String pixLink,
                                Instant expiraEm) {

    public static PagamentoResponse de(Pagamento pagamento) {
        boolean aguardando = pagamento.estaAguardando();

        return new PagamentoResponse(pagamento.getPedidoId(), pagamento.getTransacaoId(), pagamento.getForma(),
                pagamento.getStatus(), pagamento.getValorTotal(), pagamento.getParcelas(),
                pagamento.getValorParcela(), pagamento.getValorPago(),
                aguardando ? pagamento.getPixCopiaECola() : null,
                aguardando ? pagamento.getPixQrBase64() : null,
                aguardando ? pagamento.getPixLink() : null,
                pagamento.getExpiraEm());
    }
}
