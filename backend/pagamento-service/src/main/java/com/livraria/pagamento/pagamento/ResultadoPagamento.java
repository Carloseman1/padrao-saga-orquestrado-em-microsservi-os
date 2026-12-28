package com.livraria.pagamento.pagamento;

import com.livraria.pagamento.mercadopago.dto.OrdemResponse;

public enum ResultadoPagamento {
    APROVADO,
    RECUSADO,
    AGUARDANDO;

    public  static ResultadoPagamento de(OrdemResponse ordem) {
        String status = ordem.status() == null ? "" : ordem.status();
        return switch (status) {
            case "processed" -> APROVADO;
            case "failed", "canceled", "expired" -> RECUSADO;
            default -> AGUARDANDO;
        };
    }
}
