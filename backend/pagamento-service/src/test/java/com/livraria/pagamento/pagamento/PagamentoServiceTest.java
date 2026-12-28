package com.livraria.pagamento.pagamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.livraria.pagamento.mercadopago.MercadoPagoClient;
import com.livraria.pagamento.mercadopago.MercadoPagoProperties;
import com.livraria.pagamento.mercadopago.MontadorDeOrdem;
import com.livraria.pagamento.mercadopago.dto.OrdemRequest;
import com.livraria.pagamento.mercadopago.dto.OrdemResponse;
import com.livraria.pagamento.mercadopago.exceptions.MercadoPagoException;
import com.livraria.pagamento.saga.ConversorJson;
import com.livraria.pagamento.saga.DadosCartao;
import com.livraria.pagamento.saga.Evento;
import com.livraria.pagamento.saga.Historico;
import com.livraria.pagamento.saga.ItemPedido;
import com.livraria.pagamento.saga.Livro;
import com.livraria.pagamento.saga.OrquestradorProducer;
import com.livraria.pagamento.saga.Pedido;
import com.livraria.pagamento.saga.StatusSaga;

@ExtendWith(MockitoExtension.class)
class PagamentoServiceTest {

    private static final Clock OUTUBRO_DE_2026 =
            Clock.fixed(Instant.parse("2026-10-12T10:00:00Z"), ZoneId.of("UTC"));
    private static final String PEDIDO = "pedido-1";
    private static final String TRANSACAO = "transacao-1";
    private static final Long USUARIO = 7L;
    private static final DadosCartao CARTAO = new DadosCartao("token-1", "master", "credit_card", 3);
    private static final MercadoPagoProperties PROPRIEDADES = new MercadoPagoProperties(
            "https://mp.teste", "segredo", "comprador@testuser.com", "APRO", Duration.ofMinutes(30),
            Duration.ofMinutes(6), Duration.ofSeconds(30));
    private static final ConversorJson CONVERSOR = new ConversorJson(new ObjectMapper().registerModule(new JavaTimeModule()));

    @Mock
    private PagamentoRepository pagamentoRepository;

    @Mock
    private OrquestradorProducer orquestradorProducer;

    @Mock
    private MercadoPagoClient mercadoPagoClient;

    private PagamentoService pagamentoService;

    @BeforeEach
    void criarService() {
        pagamentoService = new PagamentoService(pagamentoRepository, mercadoPagoClient,
                new MontadorDeOrdem(PROPRIEDADES), PROPRIEDADES, orquestradorProducer, CONVERSOR,
                new TransactionTemplate(mock(PlatformTransactionManager.class)), OUTUBRO_DE_2026);
    }

    @Test
    void realiza_pagamento_e_preenche_os_totais_do_pedido() {
        responder("processed", "accredited");
        Evento evento = evento(new ItemPedido(new Livro("DOM_CASMURRO", new BigDecimal("30.00")), 2),
                new ItemPedido(new Livro("IRACEMA", new BigDecimal("15.50")), 1));

        pagamentoService.realizar(evento);

        assertThat(evento.getStatus()).isEqualTo(StatusSaga.SUCESSO);
        assertThat(evento.getOrigem()).isEqualTo("PAGAMENTO_SERVICE");
        assertThat(evento.getPedido().getValorTotal()).isEqualByComparingTo("75.50");
        assertThat(evento.getPedido().getQuantidadeTotal()).isEqualTo(3);
        verify(orquestradorProducer).enviar(evento);
    }

    @Test
    void soma_os_centavos_sem_erro_de_arredondamento() {
        responder("processed", "accredited");
        Evento evento = evento(new ItemPedido(new Livro("O_CORTICO", new BigDecimal("29.90")), 3));

        pagamentoService.realizar(evento);

        assertThat(evento.getPedido().getValorTotal()).isEqualTo(new BigDecimal("89.70"));
    }

    @Test
    void pede_rollback_quando_valor_esta_abaixo_do_minimo() {
        Evento evento = evento(new ItemPedido(new Livro("DOM_CASMURRO", new BigDecimal("0.05")), 1));

        pagamentoService.realizar(evento);

        assertThat(evento.getStatus()).isEqualTo(StatusSaga.ROLLBACK_PENDENTE);
        assertThat(ultimaMensagem(evento))
                .isEqualTo("Falha ao realizar o pagamento: O valor mínimo para pagamento é R$ 0,10.");
        assertThat(statusGravado()).isEqualTo(StatusPagamento.RECUSADO);
        verify(mercadoPagoClient, never()).criarOrdem(any(), any());
        verify(orquestradorProducer).enviar(evento);
    }

    @Test
    void ignora_mensagem_duplicada_sem_responder_ao_orquestrador() {
        when(pagamentoRepository.existsByPedidoIdAndTransacaoId(PEDIDO, TRANSACAO)).thenReturn(true);
        Evento evento = evento(new ItemPedido(new Livro("DOM_CASMURRO", new BigDecimal("30.00")), 1));

        pagamentoService.realizar(evento);

        assertThat(evento.getStatus()).isNull();
        verify(mercadoPagoClient, never()).criarOrdem(any(), any());
        verify(pagamentoRepository, never()).save(any());
        verify(orquestradorProducer, never()).enviar(any());
    }

    @Test
    void ignora_duplicata_recusada_pelo_banco() {
        responder("processed", "accredited");
        when(pagamentoRepository.save(any(Pagamento.class)))
                .thenThrow(new DataIntegrityViolationException("uk_pagamento_pedido_transacao"));
        Evento evento = evento(new ItemPedido(new Livro("DOM_CASMURRO", new BigDecimal("30.00")), 1));

        pagamentoService.realizar(evento);

        verify(orquestradorProducer, never()).enviar(any());
    }

    @Test
    void estorna_pagamento_existente() {
        Pagamento pagamento = new Pagamento(PEDIDO, TRANSACAO, 2, new BigDecimal("60.00"), LocalDateTime.now(OUTUBRO_DE_2026));
        pagamento.registrarOrdem("ORD1", "PAY1", "accredited");
        when(mercadoPagoClient.reembolsarOrdem("ORD1", "estorno-" + TRANSACAO))
                .thenReturn(ordem("refunded", "refunded", null));
        when(pagamentoRepository.findByPedidoIdAndTransacaoId(PEDIDO, TRANSACAO)).thenReturn(Optional.of(pagamento));
        Evento evento = evento(new ItemPedido(new Livro("DOM_CASMURRO", new BigDecimal("30.00")), 2));

        pagamentoService.estornar(evento);

        assertThat(pagamento.getStatus()).isEqualTo(StatusPagamento.ESTORNADO);
        assertThat(evento.getStatus()).isEqualTo(StatusSaga.FALHA);
        assertThat(evento.getPedido().getValorTotal()).isEqualByComparingTo("60.00");
        assertThat(ultimaMensagem(evento)).isEqualTo("Estorno do pagamento realizado.");
    }

    @Test
    void nao_estorna_pagamento_que_foi_recusado() {
        Pagamento recusado = new Pagamento(PEDIDO, TRANSACAO, 1, new BigDecimal("0.05"), LocalDateTime.now(OUTUBRO_DE_2026));
        recusado.recusar(LocalDateTime.now(OUTUBRO_DE_2026));
        when(pagamentoRepository.findByPedidoIdAndTransacaoId(PEDIDO, TRANSACAO)).thenReturn(Optional.of(recusado));
        Evento evento = evento(new ItemPedido(new Livro("DOM_CASMURRO", new BigDecimal("0.05")), 1));

        pagamentoService.estornar(evento);

        assertThat(recusado.getStatus()).isEqualTo(StatusPagamento.RECUSADO);
        assertThat(evento.getStatus()).isEqualTo(StatusSaga.FALHA);
        assertThat(ultimaMensagem(evento)).isEqualTo("Pagamento recusado, não há o que estornar.");
        verify(pagamentoRepository, never()).save(any());
        verify(orquestradorProducer).enviar(evento);
    }

    @Test
    void registra_falha_quando_nao_ha_pagamento_para_estornar() {
        when(pagamentoRepository.findByPedidoIdAndTransacaoId(PEDIDO, TRANSACAO)).thenReturn(Optional.empty());
        Evento evento = evento(new ItemPedido(new Livro("DOM_CASMURRO", new BigDecimal("30.00")), 1));

        pagamentoService.estornar(evento);

        assertThat(evento.getStatus()).isEqualTo(StatusSaga.FALHA);
        assertThat(ultimaMensagem(evento)).isEqualTo("Pagamento não encontrado, não há o que estornar.");
        verify(orquestradorProducer).enviar(evento);
    }

    @Test
    void cobra_o_cartao_com_o_valor_calculado_e_a_transacao_como_chave() {
        responder("processed", "accredited");

        pagamentoService.realizar(umLivro());

        ArgumentCaptor<OrdemRequest> enviada = ArgumentCaptor.forClass(OrdemRequest.class);
        verify(mercadoPagoClient).criarOrdem(enviada.capture(), eq(TRANSACAO));
        assertThat(enviada.getValue().valorTotal()).isEqualTo("30.00");
        assertThat(enviada.getValue().referenciaExterna()).isEqualTo(TRANSACAO);
        assertThat(enviada.getValue().pagador()).isEqualTo(new OrdemRequest.Pagador("comprador@testuser.com", null));
        assertThat(enviada.getValue().transacoes().pagamentos()).containsExactly(new OrdemRequest.Pagamento("30.00",
                new OrdemRequest.MeioPagamento("master", "credit_card", "token-1", 3), null));
    }

    @Test
    void cartao_aprovado_guarda_os_dados_da_cobranca() {
        responder("processed", "accredited");

        pagamentoService.realizar(umLivro());

        Pagamento gravado = gravado();
        assertThat(gravado.getStatus()).isEqualTo(StatusPagamento.APROVADO);
        assertThat(gravado.getUsuarioId()).isEqualTo(USUARIO);
        assertThat(gravado.getForma()).isEqualTo(FormaPagamento.CARTAO);
        assertThat(gravado.getMpOrdemId()).isEqualTo("ORD1");
        assertThat(gravado.getMpPagamentoId()).isEqualTo("PAY1");
        assertThat(gravado.getParcelas()).isEqualTo(3);
        assertThat(gravado.getValorPago()).isEqualByComparingTo("33.00");
    }

    @Test
    void cartao_recusado_pede_rollback_com_o_motivo_para_o_cliente() {
        responder("failed", "insufficient_amount");
        Evento evento = umLivro();

        pagamentoService.realizar(evento);

        assertThat(evento.getStatus()).isEqualTo(StatusSaga.ROLLBACK_PENDENTE);
        assertThat(ultimaMensagem(evento))
                .isEqualTo("Falha ao realizar o pagamento: Saldo insuficiente no cartão.");
        assertThat(gravado().getStatus()).isEqualTo(StatusPagamento.RECUSADO);
    }

    @Test
    void o_token_do_cartao_nao_segue_na_saga() {
        responder("processed", "accredited");
        Evento evento = umLivro();

        pagamentoService.realizar(evento);

        assertThat(evento.getPedido().getCartao()).isNull();
    }

    @Test
    void cartao_em_analise_espera_sem_responder_ao_orquestrador() {
        responder("processing", "in_process");

        pagamentoService.realizar(umLivro());

        Pagamento gravado = gravado();
        assertThat(gravado.estaAguardando()).isTrue();
        assertThat(gravado.getEventoPendente()).doesNotContain("token-1");
        assertThat(CONVERSOR.paraEvento(gravado.getEventoPendente()).getTransacaoId()).isEqualTo(TRANSACAO);
        verify(orquestradorProducer, never()).enviar(any());
    }

    @Test
    void pix_na_espera_de_teste_nao_consulta_o_mercado_pago() {
        pagamentoService.conferir(pixAguardando(Duration.ofSeconds(29)));

        verify(mercadoPagoClient, never()).buscarOrdem(any());
    }

    @Test
    void pix_dentro_do_prazo_continua_esperando() {
        when(mercadoPagoClient.buscarOrdem("ORD1")).thenReturn(ordem("action_required", "waiting_transfer", null));
        Pagamento pagamento = pixAguardando(Duration.ofMinutes(5));

        pagamentoService.conferir(pagamento);

        assertThat(pagamento.getStatus()).isEqualTo(StatusPagamento.AGUARDANDO_PAGAMENTO);
        verify(mercadoPagoClient, never()).cancelarOrdem(any(), any());
    }

    @Test
    void pix_vencido_e_cancelado_e_a_saga_volta() {
        when(mercadoPagoClient.buscarOrdem("ORD1")).thenReturn(ordem("action_required", "waiting_transfer", null));
        when(mercadoPagoClient.cancelarOrdem("ORD1", "cancelar-" + TRANSACAO))
                .thenReturn(ordem("canceled", "canceled_transaction", null));
        Pagamento pagamento = pixAguardando(Duration.ofMinutes(6));

        pagamentoService.conferir(pagamento);

        assertThat(pagamento.getStatus()).isEqualTo(StatusPagamento.EXPIRADO);
        verify(orquestradorProducer).enviar(any());
    }

    @Test
    void pix_pago_no_ultimo_instante_e_aprovado_sem_cancelar() {
        when(mercadoPagoClient.buscarOrdem("ORD1")).thenReturn(ordem("processed", "accredited", null));
        Pagamento pagamento = pixAguardando(Duration.ofMinutes(6));

        pagamentoService.conferir(pagamento);

        assertThat(pagamento.getStatus()).isEqualTo(StatusPagamento.APROVADO);
        verify(mercadoPagoClient, never()).cancelarOrdem(any(), any());
    }

    private Pagamento pixAguardando(Duration idade) {
        Evento evento = evento(new ItemPedido(new Livro("DOM_CASMURRO", new BigDecimal("30.00")), 1));
        LocalDateTime criadoEm = LocalDateTime.now(OUTUBRO_DE_2026).minus(idade);
        Pagamento pagamento = new Pagamento(PEDIDO, TRANSACAO, 1, new BigDecimal("30.00"), criadoEm);
        pagamento.identificarComprador(USUARIO, FormaPagamento.PIX);
        pagamento.registrarOrdem("ORD1", "PAY1", "waiting_transfer");
        pagamento.registrarPix("copia-e-cola", "qr", null,
                OUTUBRO_DE_2026.instant().minus(idade).plus(Duration.ofMinutes(6)));
        pagamento.aguardar(CONVERSOR.paraJson(evento), criadoEm);
        return pagamento;
    }

    @Test
    void pix_guarda_o_qr_code_e_espera_o_pagamento() {
        OrdemResponse.MeioPagamento pix = new OrdemResponse.MeioPagamento("pix", "bank_transfer", null, null,
                "copia-e-cola", "qr", "https://link");
        when(mercadoPagoClient.criarOrdem(any(), any()))
                .thenReturn(ordem("action_required", "waiting_transfer", pix));
        Evento evento = umLivro();
        evento.getPedido().setFormaPagamento(FormaPagamento.PIX);
        evento.getPedido().setCartao(null);

        pagamentoService.realizar(evento);

        ArgumentCaptor<OrdemRequest> enviada = ArgumentCaptor.forClass(OrdemRequest.class);
        verify(mercadoPagoClient).criarOrdem(enviada.capture(), any());
        assertThat(enviada.getValue().pagador().primeiroNome()).isEqualTo("APRO");
        assertThat(enviada.getValue().transacoes().pagamentos()).containsExactly(new OrdemRequest.Pagamento("30.00",
                new OrdemRequest.MeioPagamento("pix", "bank_transfer", null, null), "PT30M"));
        Pagamento gravado = gravado();
        assertThat(gravado.estaAguardando()).isTrue();
        assertThat(gravado.getPixCopiaECola()).isEqualTo("copia-e-cola");
        assertThat(gravado.getExpiraEm()).isEqualTo(Instant.parse("2026-10-12T10:06:00Z"));
        verify(orquestradorProducer, never()).enviar(any());
    }

    @Test
    void resultado_incerto_repete_uma_vez_com_a_mesma_chave() {
        when(mercadoPagoClient.criarOrdem(any(), eq(TRANSACAO)))
                .thenThrow(new MercadoPagoException("timeout", true, null))
                .thenReturn(ordem("processed", "accredited", cartao()));
        Evento evento = umLivro();

        pagamentoService.realizar(evento);

        verify(mercadoPagoClient, times(2)).criarOrdem(any(), eq(TRANSACAO));
        assertThat(evento.getStatus()).isEqualTo(StatusSaga.SUCESSO);
    }

    @Test
    void se_continuar_incerto_nao_diz_ao_cliente_que_foi_recusado() {
        when(mercadoPagoClient.criarOrdem(any(), any())).thenThrow(new MercadoPagoException("timeout", true, null));

        pagamentoService.realizar(umLivro());

        assertThat(gravado().estaAguardando()).isTrue();
        verify(orquestradorProducer, never()).enviar(any());
    }

    @Test
    void erro_sem_cobranca_pede_rollback_sem_repetir() {
        when(mercadoPagoClient.criarOrdem(any(), any())).thenThrow(new MercadoPagoException("400", false, null));
        Evento evento = umLivro();

        pagamentoService.realizar(evento);

        verify(mercadoPagoClient, times(1)).criarOrdem(any(), any());
        assertThat(evento.getStatus()).isEqualTo(StatusSaga.ROLLBACK_PENDENTE);
        assertThat(gravado().getStatus()).isEqualTo(StatusPagamento.RECUSADO);
    }

    @Test
    void banco_fora_do_ar_depois_da_cobranca_devolve_a_mensagem_ao_kafka() {
        responder("processed", "accredited");
        when(pagamentoRepository.save(any(Pagamento.class))).thenThrow(new IllegalStateException("banco fora do ar"));

        assertThatThrownBy(() -> pagamentoService.realizar(umLivro())).isInstanceOf(IllegalStateException.class);

        verify(orquestradorProducer, never()).enviar(any());
    }

    private StatusPagamento statusGravado() {
        ArgumentCaptor<Pagamento> gravado = ArgumentCaptor.forClass(Pagamento.class);
        verify(pagamentoRepository).save(gravado.capture());
        return gravado.getValue().getStatus();
    }

    private Pagamento gravado() {
        ArgumentCaptor<Pagamento> gravado = ArgumentCaptor.forClass(Pagamento.class);
        verify(pagamentoRepository).save(gravado.capture());
        return gravado.getValue();
    }

    private void responder(String status, String detalhe) {
        when(mercadoPagoClient.criarOrdem(any(), any())).thenReturn(ordem(status, detalhe, cartao()));
    }

    private OrdemResponse.MeioPagamento cartao() {
        return new OrdemResponse.MeioPagamento("master", "credit_card", 3, new BigDecimal("11.00"), null, null, null);
    }

    private OrdemResponse ordem(String status, String detalhe, OrdemResponse.MeioPagamento meio) {
        return new OrdemResponse("ORD1", status, detalhe, new OrdemResponse.Transacoes(List.of(
                new OrdemResponse.Pagamento("PAY1", status, detalhe, new BigDecimal("33.00"), null, meio))));
    }

    private Evento umLivro() {
        return evento(new ItemPedido(new Livro("DOM_CASMURRO", new BigDecimal("30.00")), 1));
    }

    private Evento evento(ItemPedido... itens) {
        Pedido pedido = new Pedido();
        pedido.setId(PEDIDO);
        pedido.setItens(List.of(itens));
        pedido.setUsuarioId(USUARIO);
        pedido.setFormaPagamento(FormaPagamento.CARTAO);
        pedido.setCartao(CARTAO);

        Evento evento = new Evento();
        evento.setVersao(Evento.VERSAO_ATUAL);
        evento.setTransacaoId(TRANSACAO);
        evento.setPedido(pedido);
        return evento;
    }

    private String ultimaMensagem(Evento evento) {
        List<Historico> historico = evento.getHistorico();
        return historico.get(historico.size() - 1).mensagem();
    }
}
