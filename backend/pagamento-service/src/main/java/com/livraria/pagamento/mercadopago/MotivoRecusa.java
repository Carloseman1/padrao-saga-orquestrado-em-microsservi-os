package com.livraria.pagamento.mercadopago;

import com.livraria.pagamento.mercadopago.dto.OrdemResponse;

public final class MotivoRecusa {

    private MotivoRecusa() {}

    public static String de(OrdemResponse ordem) {
        String detalhe = ordem.pagamento()
                .map(OrdemResponse.Pagamento::statusDetalhe)
                .orElse(ordem.statusDetalhe());

        return switch (detalhe == null ? "" : detalhe) {
            case "insufficient_amount", "card_insufficient_amount" -> "Saldo insuficiente no cartão.";
            case "bad_filled_card_data" -> "Confira o número, a validade e o código de segurança do cartão.";
            case "required_call_for_authorize" -> "Autorize a compra com o banco e tente novamente.";
            case "card_disabled" -> "O cartão está desabilitado. Fale com o banco ou use outro cartão.";
            case "amount_limit_exceeded" -> "O valor passa do limite do cartão.";
            case "invalid_installments" -> "O cartão não aceita esse número de parcelas.";
            case "max_attempts_exceeded" -> "Limite de tentativas atingido. Use outro cartão.";
            case "expired" -> "O prazo para pagar terminou.";
            default -> "O pagamento não foi autorizado. Use outro cartão ou outra forma de pagamento.";
        };
    }
}
