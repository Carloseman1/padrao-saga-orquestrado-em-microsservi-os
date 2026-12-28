package com.livraria.pagamento.mercadopago;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.livraria.pagamento.mercadopago.dto.OrdemResponse;

class MotivoRecusaTest {

    @Test
    void usa_o_detalhe_do_pagamento_e_nao_o_da_ordem() {
        assertThat(MotivoRecusa.de(ordem("bad_filled_card_data")))
                .isEqualTo("Confira o número, a validade e o código de segurança do cartão.");
    }

    @Test
    void motivo_desconhecido_vira_uma_mensagem_generica() {
        assertThat(MotivoRecusa.de(ordem("codigo_novo"))).startsWith("O pagamento não foi autorizado.");
        assertThat(MotivoRecusa.de(new OrdemResponse("ORD1", "failed", null, null)))
                .startsWith("O pagamento não foi autorizado.");
    }

    private OrdemResponse ordem(String detalhe) {
        return new OrdemResponse("ORD1", "failed", "failed", new OrdemResponse.Transacoes(List.of(
                new OrdemResponse.Pagamento("PAY1", "failed", detalhe, null, null, null))));
    }
}
