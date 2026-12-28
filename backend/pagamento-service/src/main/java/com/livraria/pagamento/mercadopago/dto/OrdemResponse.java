package com.livraria.pagamento.mercadopago.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OrdemResponse(@JsonProperty("id") String id,
                            @JsonProperty("status") String status,
                            @JsonProperty("status_detail") String statusDetalhe,
                            @JsonProperty("transactions") Transacoes transacoes) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Transacoes(@JsonProperty("payments") List<Pagamento> pagamentos) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Pagamento(@JsonProperty("id") String id,
                            @JsonProperty("status") String status,
                            @JsonProperty("status_detail") String statusDetalhe,
                            @JsonProperty("paid_amount") BigDecimal valorPago,
                            @JsonProperty("date_of_expiration") OffsetDateTime expiraEm,
                            @JsonProperty("payment_method") MeioPagamento meio) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record MeioPagamento(@JsonProperty("id") String id,
                                @JsonProperty("type") String tipo,
                                @JsonProperty("installments") Integer parcelas,
                                @JsonProperty("installment_amount") BigDecimal valorParcela,
                                @JsonProperty("qr_code") String pixCopiaECola,
                                @JsonProperty("qr_code_base64") String pixQrBase64,
                                @JsonProperty("ticket_url") String pixLink) {
    }

    public boolean foiReembolsada() {
        return "refunded".equals(status) || "refunded".equals(statusDetalhe);
    }

    public Optional<Pagamento> pagamento() {
        if (transacoes == null || transacoes.pagamentos() == null) {
            return Optional.empty();
        }
        return transacoes.pagamentos().stream().findFirst();
    }
}