package com.livraria.pagamento.pagamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.livraria.pagamento.pagamento.exceptions.ValorMinimoNaoAtingidoException;

class PagamentoTest {

    private static final LocalDateTime CRIACAO = LocalDateTime.of(2026, 10, 12, 10, 0);
    private static final LocalDateTime DEPOIS = CRIACAO.plusMinutes(1);
    private static final Instant EXPIRACAO = Instant.parse("2026-10-12T10:30:00Z");

    @Test
    void nasce_pendente() {
        assertThat(pagamento("50.00").getStatus()).isEqualTo(StatusPagamento.PENDENTE);
    }

    @Test
    void aprova_e_atualiza_a_data() {
        Pagamento pagamento = pagamento("50.00");

        pagamento.aprovar(DEPOIS);

        assertThat(pagamento.getStatus()).isEqualTo(StatusPagamento.APROVADO);
        assertThat(pagamento.getAtualizadoEm()).isEqualTo(DEPOIS);
        assertThat(pagamento.getCriadoEm()).isEqualTo(CRIACAO);
    }

    @Test
    void aceita_exatamente_o_valor_minimo() {
        assertThatCode(() -> pagamento("0.10").exigirValorMinimo()).doesNotThrowAnyException();
    }

    @Test
    void recusa_valor_abaixo_do_minimo() {
        Pagamento pagamento = pagamento("0.09");

        assertThatThrownBy(() -> pagamento.exigirValorMinimo()).isInstanceOf(ValorMinimoNaoAtingidoException.class);
        assertThat(pagamento.getStatus()).isEqualTo(StatusPagamento.PENDENTE);
    }

    @Test
    void estorna() {
        Pagamento pagamento = pagamento("50.00");

        pagamento.estornar(DEPOIS);

        assertThat(pagamento.getStatus()).isEqualTo(StatusPagamento.ESTORNADO);
    }

    @Test
    void pix_aguarda_o_pagamento_guardando_o_evento_da_saga() {
        Pagamento pagamento = pixAguardando();

        assertThat(pagamento.estaAguardando()).isTrue();
        assertThat(pagamento.getEventoPendente()).isEqualTo("{evento}");
        assertThat(pagamento.getAtualizadoEm()).isEqualTo(DEPOIS);
    }

    @Test
    void o_evento_guardado_e_apagado_quando_o_pagamento_se_resolve() {
        Pagamento aprovado = pixAguardando();
        Pagamento recusado = pixAguardando();
        Pagamento expirado = pixAguardando();

        aprovado.aprovar(DEPOIS);
        recusado.recusar(DEPOIS);
        expirado.expirar(DEPOIS);

        assertThat(aprovado.getEventoPendente()).isNull();
        assertThat(recusado.getEventoPendente()).isNull();
        assertThat(expirado.getEventoPendente()).isNull();
        assertThat(expirado.getStatus()).isEqualTo(StatusPagamento.EXPIRADO);
        assertThat(expirado.estaAguardando()).isFalse();
    }

    @Test
    void o_evento_da_saga_nao_aparece_no_to_string() {
        assertThat(pixAguardando().toString()).doesNotContain("{evento}");
    }

    private Pagamento pixAguardando() {
        Pagamento pagamento = pagamento("50.00");
        pagamento.registrarPix("copia-e-cola", "qr", "link", EXPIRACAO);
        pagamento.aguardar("{evento}", DEPOIS);
        return pagamento;
    }

    private Pagamento pagamento(String valor) {
        return new Pagamento("pedido-1", "transacao-1", 1, new BigDecimal(valor), CRIACAO);
    }
}
