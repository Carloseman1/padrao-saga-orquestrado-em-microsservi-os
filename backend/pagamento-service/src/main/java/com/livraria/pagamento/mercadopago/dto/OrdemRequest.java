package com.livraria.pagamento.mercadopago.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record OrdemRequest(@JsonProperty("type") String tipo,
                           @JsonProperty("processing_mode") String modoProcessamento,
                           @JsonProperty("total_amount") String valorTotal,
                           @JsonProperty("external_reference") String referenciaExterna,
                           @JsonProperty("payer") Pagador pagador,
                           @JsonProperty("transactions") Transacoes transacoes) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Pagador(@JsonProperty("email") String email,
                          @JsonProperty("first_name") String primeiroNome) {
    }

    public record Transacoes(@JsonProperty("payments") List<Pagamento> pagamentos) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Pagamento(@JsonProperty("amount") String valor,
                            @JsonProperty("payment_method") MeioPagamento meio,
                            @JsonProperty("expiration_time") String prazoExpiracao) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record MeioPagamento(@JsonProperty("id") String id,
                                @JsonProperty("type") String tipo,
                                @JsonProperty("token") String token,
                                @JsonProperty("installments") Integer parcelas) {

        @Override
        public String toString() {
            return "MeioPagamento[id=" + id + ", tipo=" + tipo + ", parcelas=" + parcelas + "]";
        }
    }
}