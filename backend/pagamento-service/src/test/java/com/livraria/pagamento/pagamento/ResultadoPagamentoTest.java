package com.livraria.pagamento.pagamento;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.livraria.pagamento.mercadopago.dto.OrdemResponse;

class ResultadoPagamentoTest {

    @ParameterizedTest
    @CsvSource({"processed,APROVADO", "failed,RECUSADO", "canceled,RECUSADO", "expired,RECUSADO",
            "action_required,AGUARDANDO", "processing,AGUARDANDO", "created,AGUARDANDO",
            "status_novo,AGUARDANDO", ",AGUARDANDO"})
    void classifica_o_status_da_ordem(String status, ResultadoPagamento esperado) {
        assertThat(ResultadoPagamento.de(new OrdemResponse("ORD1", status, null, null))).isEqualTo(esperado);
    }
}
