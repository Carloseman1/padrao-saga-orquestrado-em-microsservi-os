package com.livraria.pedido.pedido;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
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
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.livraria.pedido.devolucao.Devolucao;
import com.livraria.pedido.devolucao.DevolucaoRepository;
import com.livraria.pedido.devolucao.StatusDevolucao;
import com.livraria.pedido.evento.Historico;
import com.livraria.pedido.evento.dto.FiltrosEvento;
import com.livraria.pedido.evento.Evento;
import com.livraria.pedido.evento.EventoService;
import com.livraria.pedido.pedido.dto.NovaTentativaRequest;
import com.livraria.pedido.pedido.dto.PedidoRequest;
import com.livraria.pedido.pedido.dto.PedidoResponse;
import com.livraria.pedido.pedido.exceptions.CartaoNaoInformadoException;
import com.livraria.pedido.pedido.exceptions.DevolucaoNaoPermitidaException;
import com.livraria.pedido.pedido.exceptions.FormaPagamentoNaoInformadaException;
import com.livraria.pedido.pedido.exceptions.PedidoNaoEncontradoException;
import com.livraria.pedido.pedido.exceptions.PedidoSemItensException;
import com.livraria.pedido.pedido.exceptions.TentativaEmAndamentoException;
import com.livraria.pedido.pedido.exceptions.TentativaNaoPermitidaException;
import com.livraria.pedido.saga.SagaProducer;

@ExtendWith(MockitoExtension.class)
class PedidoServiceTest {

    private static final Clock OUTUBRO_DE_2026 =
            Clock.fixed(Instant.parse("2026-10-12T10:00:00Z"), ZoneId.of("UTC"));
    private static final ItemPedido DOM_CASMURRO = new ItemPedido(new Livro("DOM_CASMURRO", new BigDecimal("39.90")), 2);

    @Mock
    private PedidoRepository pedidoRepository;

    @Mock
    private DevolucaoRepository devolucaoRepository;

    @Mock
    private EventoService eventoService;

    @Mock
    private SagaProducer sagaProducer;

    private PedidoService pedidoService;

    private static final long USUARIO = 7L;
    private static final String EMAIL = "leitor@livraria.com";
    private static final DadosCartao CARTAO = new DadosCartao("token-1", "master", "credit_card", 1);
    private static final DadosCartao OUTRO_CARTAO = new DadosCartao("token-2", "visa", "credit_card", 3);

    @BeforeEach
    void criarService() {
        pedidoService = new PedidoService(pedidoRepository, devolucaoRepository, eventoService, sagaProducer,
                new TransactionTemplate(mock(PlatformTransactionManager.class)), OUTUBRO_DE_2026);
    }

    @Test
    void cria_pedido_com_transacao_e_data_do_relogio() {
        devolverOPedidoSalvoComId("pedido-1");
        devolverOEventoSalvo();

        Pedido pedido = pedidoService.criar(new PedidoRequest(List.of(DOM_CASMURRO), FormaPagamento.CARTAO, CARTAO, null), USUARIO, EMAIL);

        assertThat(pedido.getId()).isEqualTo("pedido-1");
        assertThat(pedido.getItens()).containsExactly(DOM_CASMURRO);
        assertThat(pedido.getTransacaoId()).startsWith(OUTUBRO_DE_2026.millis() + "_");
        assertThat(pedido.getCriadoEm()).isEqualTo(LocalDateTime.now(OUTUBRO_DE_2026));
    }

    @Test
    void inicia_a_saga_com_o_evento_do_pedido_salvo() {
        devolverOPedidoSalvoComId("pedido-1");
        devolverOEventoSalvo();

        Pedido pedido = pedidoService.criar(new PedidoRequest(List.of(DOM_CASMURRO), FormaPagamento.CARTAO, CARTAO, null), USUARIO, EMAIL);

        ArgumentCaptor<Evento> capturado = ArgumentCaptor.forClass(Evento.class);
        verify(sagaProducer).iniciar(capturado.capture());
        Evento evento = capturado.getValue();

        assertThat(evento.getPedidoId()).isEqualTo("pedido-1");
        assertThat(evento.getTransacaoId()).isEqualTo(pedido.getTransacaoId());
        assertThat(evento.getPedido()).isEqualTo(pedido);
    }

    @Test
    void recusa_pedido_sem_itens() {
        assertThatThrownBy(() -> pedidoService.criar(new PedidoRequest(List.of(), FormaPagamento.CARTAO, CARTAO, null), USUARIO, EMAIL))
                .isInstanceOf(PedidoSemItensException.class);

        verify(pedidoRepository, never()).save(any());
        verify(sagaProducer, never()).iniciar(any());
    }

    @Test
    void recusa_pedido_com_itens_nulos() {
        assertThatThrownBy(() -> pedidoService.criar(new PedidoRequest(null, FormaPagamento.CARTAO, CARTAO, null), USUARIO, EMAIL))
                .isInstanceOf(PedidoSemItensException.class);
    }

    @Test
    void o_pedido_fica_com_o_usuario_logado() {
        devolverOPedidoSalvoComId("pedido-1");
        devolverOEventoSalvo();

        Pedido pedido = pedidoService.criar(new PedidoRequest(List.of(DOM_CASMURRO), FormaPagamento.CARTAO, CARTAO, null), USUARIO, EMAIL);

        assertThat(pedido.getUsuarioId()).isEqualTo(USUARIO);
        assertThat(pedido.getFormaPagamento()).isEqualTo(FormaPagamento.CARTAO);
        assertThat(pedido.getCartao()).isEqualTo(CARTAO);
    }

    @Test
    void o_pedido_guarda_uma_copia_do_endereco_de_entrega() {
        devolverOPedidoSalvoComId("pedido-1");
        devolverOEventoSalvo();
        EnderecoEntrega endereco = new EnderecoEntrega("89042200", "Rua Guabiruba", "100", null, "Água Verde",
                "Blumenau", "SC");

        Pedido pedido = pedidoService.criar(new PedidoRequest(List.of(DOM_CASMURRO), FormaPagamento.CARTAO, CARTAO, endereco), USUARIO, EMAIL);

        assertThat(pedido.getEnderecoEntrega()).isEqualTo(endereco);
        assertThat(PedidoResponse.de(pedido).enderecoEntrega().cidade()).isEqualTo("Blumenau");
    }

    @Test
    void recusa_pedido_sem_cartao() {
        assertThatThrownBy(() -> pedidoService.criar(new PedidoRequest(List.of(DOM_CASMURRO), FormaPagamento.CARTAO, null, null), USUARIO, EMAIL))
                .isInstanceOf(CartaoNaoInformadoException.class);

        verify(pedidoRepository, never()).save(any());
    }

    @Test
    void recusa_pedido_com_cartao_sem_token() {
        DadosCartao semToken = new DadosCartao(" ", "master", "credit_card", 1);

        assertThatThrownBy(() -> pedidoService.criar(
                new PedidoRequest(List.of(DOM_CASMURRO), FormaPagamento.CARTAO, semToken, null), USUARIO, EMAIL))
                .isInstanceOf(CartaoNaoInformadoException.class);
    }

    @Test
    void recusa_pedido_sem_forma_de_pagamento() {
        assertThatThrownBy(() -> pedidoService.criar(
                new PedidoRequest(List.of(DOM_CASMURRO), null, CARTAO, null), USUARIO, EMAIL))
                .isInstanceOf(FormaPagamentoNaoInformadaException.class);

        verify(pedidoRepository, never()).save(any());
    }

    @Test
    void pedido_no_pix_nao_precisa_de_cartao() {
        devolverOPedidoSalvoComId("pedido-1");
        devolverOEventoSalvo();

        Pedido pedido = pedidoService.criar(
                new PedidoRequest(List.of(DOM_CASMURRO), FormaPagamento.PIX, null, null), USUARIO, EMAIL);

        assertThat(pedido.getFormaPagamento()).isEqualTo(FormaPagamento.PIX);
        assertThat(pedido.getCartao()).isNull();
    }

    @Test
    void nova_tentativa_pode_trocar_o_cartao_pelo_pix() {
        Pedido pedido = pedidoComPagamentoRecusado();
        when(pedidoRepository.findByIdAndUsuarioId("pedido-1", USUARIO)).thenReturn(Optional.of(pedido));
        when(pedidoRepository.save(pedido)).thenReturn(pedido);
        devolverOEventoSalvo();

        Pedido emAndamento = pedidoService.tentarDeNovo("pedido-1",
                new NovaTentativaRequest(FormaPagamento.PIX, null), USUARIO, EMAIL);

        assertThat(emAndamento.getFormaPagamento()).isEqualTo(FormaPagamento.PIX);
        assertThat(emAndamento.getCartao()).isNull();
        assertThat(emAndamento.getTentativas()).singleElement()
                .satisfies(tentativa -> assertThat(tentativa.forma()).isEqualTo(FormaPagamento.CARTAO));
    }

    @Test
    void pedido_novo_comeca_processando() {
        devolverOPedidoSalvoComId("pedido-1");
        devolverOEventoSalvo();

        Pedido pedido = pedidoService.criar(new PedidoRequest(List.of(DOM_CASMURRO), FormaPagamento.CARTAO, CARTAO, null), USUARIO, EMAIL);

        assertThat(pedido.getStatus()).isEqualTo(StatusPedido.PROCESSANDO);
        assertThat(pedido.getTentativas()).isEmpty();
    }

    @Test
    void busca_so_o_pedido_do_usuario_logado() {
        when(pedidoRepository.findByIdAndUsuarioId("pedido-1", 8L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> pedidoService.buscar("pedido-1", 8L))
                .isInstanceOf(PedidoNaoEncontradoException.class);
    }

    @Test
    void pagamento_recusado_aceita_outro_cartao_numa_nova_transacao() {
        Pedido pedido = pedidoComPagamentoRecusado();
        String transacaoRecusada = pedido.getTransacaoId();
        when(pedidoRepository.findByIdAndUsuarioId("pedido-1", USUARIO)).thenReturn(Optional.of(pedido));
        when(pedidoRepository.save(pedido)).thenReturn(pedido);
        devolverOEventoSalvo();

        Pedido emAndamento = pedidoService.tentarDeNovo("pedido-1", new NovaTentativaRequest(FormaPagamento.CARTAO, OUTRO_CARTAO), USUARIO, EMAIL);

        assertThat(emAndamento.getStatus()).isEqualTo(StatusPedido.PROCESSANDO);
        assertThat(emAndamento.getMotivo()).isNull();
        assertThat(emAndamento.getCartao()).isEqualTo(OUTRO_CARTAO);
        assertThat(emAndamento.getTransacaoId()).isNotEqualTo(transacaoRecusada);
        assertThat(emAndamento.getTentativas()).singleElement()
                .satisfies(tentativa -> assertThat(tentativa.transacaoId()).isEqualTo(transacaoRecusada));

        ArgumentCaptor<Evento> capturado = ArgumentCaptor.forClass(Evento.class);
        verify(sagaProducer).iniciar(capturado.capture());
        assertThat(capturado.getValue().getTransacaoId()).isEqualTo(emAndamento.getTransacaoId());
        assertThat(capturado.getValue().getPedido().getCartao()).isEqualTo(OUTRO_CARTAO);
    }

    @Test
    void nao_tenta_de_novo_um_pedido_que_nao_teve_o_pagamento_recusado() {
        Pedido pedido = pedidoSalvo();
        pedido.finalizar(pedido.getTransacaoId(), StatusPedido.FALHOU, "Estoque insuficiente.",
                LocalDateTime.now(OUTUBRO_DE_2026));
        when(pedidoRepository.findByIdAndUsuarioId("pedido-1", USUARIO)).thenReturn(Optional.of(pedido));

        assertThatThrownBy(() -> pedidoService.tentarDeNovo("pedido-1", new NovaTentativaRequest(FormaPagamento.CARTAO, OUTRO_CARTAO), USUARIO, EMAIL))
                .isInstanceOf(TentativaNaoPermitidaException.class);

        verify(pedidoRepository, never()).save(any());
        verify(sagaProducer, never()).iniciar(any());
    }

    @Test
    void nova_tentativa_exige_um_cartao() {
        when(pedidoRepository.findByIdAndUsuarioId("pedido-1", USUARIO))
                .thenReturn(Optional.of(pedidoComPagamentoRecusado()));

        assertThatThrownBy(() -> pedidoService.tentarDeNovo("pedido-1", new NovaTentativaRequest(FormaPagamento.CARTAO, null), USUARIO, EMAIL))
                .isInstanceOf(CartaoNaoInformadoException.class);

        verify(sagaProducer, never()).iniciar(any());
    }

    @Test
    void clique_duplo_recusa_a_segunda_tentativa() {
        Pedido pedido = pedidoComPagamentoRecusado();
        when(pedidoRepository.findByIdAndUsuarioId("pedido-1", USUARIO)).thenReturn(Optional.of(pedido));
        when(pedidoRepository.save(pedido)).thenThrow(new OptimisticLockingFailureException("versao antiga"));

        assertThatThrownBy(() -> pedidoService.tentarDeNovo("pedido-1", new NovaTentativaRequest(FormaPagamento.CARTAO, OUTRO_CARTAO), USUARIO, EMAIL))
                .isInstanceOf(TentativaEmAndamentoException.class);

        verify(sagaProducer, never()).iniciar(any());
    }

    @Test
    void devolucao_do_pedido_concluido_dispara_a_compensacao_da_mesma_transacao() {
        Pedido pedido = pedidoConcluido();
        when(pedidoRepository.findByIdAndUsuarioId("pedido-1", USUARIO)).thenReturn(Optional.of(pedido));
        when(pedidoRepository.save(pedido)).thenReturn(pedido);
        Evento venda = vendaConcluida(pedido);
        when(eventoService.buscar(new FiltrosEvento(null, "transacao-1"), USUARIO)).thenReturn(venda);
        devolverOEventoSalvo();

        Pedido devolvendo = pedidoService.devolver("pedido-1", USUARIO);

        assertThat(devolvendo.getStatus()).isEqualTo(StatusPedido.DEVOLVENDO);
        ArgumentCaptor<Evento> capturado = ArgumentCaptor.forClass(Evento.class);
        verify(sagaProducer).compensar(capturado.capture());
        assertThat(capturado.getValue().getTransacaoId()).isEqualTo("transacao-1");
        assertThat(capturado.getValue().getOrigem()).isEqualTo("PEDIDO_SERVICE");
        assertThat(capturado.getValue().getStatus()).isEqualTo("ROLLBACK_PENDENTE");
    }

    @Test
    void devolucao_cria_outro_evento_e_nao_altera_o_da_venda() {
        Pedido pedido = pedidoConcluido();
        when(pedidoRepository.findByIdAndUsuarioId("pedido-1", USUARIO)).thenReturn(Optional.of(pedido));
        when(pedidoRepository.save(pedido)).thenReturn(pedido);
        Evento venda = vendaConcluida(pedido);
        when(eventoService.buscar(any(), any())).thenReturn(venda);
        devolverOEventoSalvo();

        pedidoService.devolver("pedido-1", USUARIO);

        ArgumentCaptor<Evento> salvo = ArgumentCaptor.forClass(Evento.class);
        verify(eventoService).salvar(salvo.capture());
        assertThat(salvo.getValue()).isNotSameAs(venda);
        assertThat(salvo.getValue().getId()).isNull();
        assertThat(salvo.getValue().getHistorico()).singleElement()
                .satisfies(registro -> assertThat(registro.origem()).isEqualTo("PEDIDO_SERVICE"));
        assertThat(venda.getStatus()).isEqualTo("SUCESSO");
        assertThat(venda.getHistorico()).hasSize(1);
    }

    @Test
    void devolucao_fica_registrada_com_o_cliente_e_o_valor_da_venda() {
        Pedido pedido = pedidoConcluido();
        when(pedidoRepository.findByIdAndUsuarioId("pedido-1", USUARIO)).thenReturn(Optional.of(pedido));
        when(pedidoRepository.save(pedido)).thenReturn(pedido);
        Evento venda = vendaConcluida(pedido);
        when(eventoService.buscar(any(), any())).thenReturn(venda);
        devolverOEventoSalvo();

        pedidoService.devolver("pedido-1", USUARIO);

        ArgumentCaptor<Devolucao> salva = ArgumentCaptor.forClass(Devolucao.class);
        verify(devolucaoRepository).save(salva.capture());
        assertThat(salva.getValue().getPedidoId()).isEqualTo("pedido-1");
        assertThat(salva.getValue().getTransacaoId()).isEqualTo("transacao-1");
        assertThat(salva.getValue().getUsuarioId()).isEqualTo(USUARIO);
        assertThat(salva.getValue().getValor()).isEqualByComparingTo("79.80");
        assertThat(salva.getValue().getStatus()).isEqualTo(StatusDevolucao.SOLICITADA);
        assertThat(salva.getValue().getSolicitadaEm()).isEqualTo(LocalDateTime.now(OUTUBRO_DE_2026));
    }

    @Test
    void nao_devolve_um_pedido_que_nao_foi_concluido() {
        when(pedidoRepository.findByIdAndUsuarioId("pedido-1", USUARIO))
                .thenReturn(Optional.of(pedidoComPagamentoRecusado()));

        assertThatThrownBy(() -> pedidoService.devolver("pedido-1", USUARIO))
                .isInstanceOf(DevolucaoNaoPermitidaException.class);

        verify(sagaProducer, never()).compensar(any());
    }

    @Test
    void clique_duplo_nao_devolve_duas_vezes() {
        Pedido pedido = pedidoConcluido();
        when(pedidoRepository.findByIdAndUsuarioId("pedido-1", USUARIO)).thenReturn(Optional.of(pedido));
        when(pedidoRepository.save(pedido)).thenThrow(new OptimisticLockingFailureException("versao antiga"));
        when(eventoService.buscar(any(), any())).thenReturn(new Evento(pedido, LocalDateTime.now(OUTUBRO_DE_2026)));

        assertThatThrownBy(() -> pedidoService.devolver("pedido-1", USUARIO))
                .isInstanceOf(DevolucaoNaoPermitidaException.class);

        verify(sagaProducer, never()).compensar(any());
    }

    private Pedido pedidoConcluido() {
        Pedido pedido = pedidoSalvo();
        pedido.finalizar("transacao-1", StatusPedido.CONCLUIDO, null, LocalDateTime.now(OUTUBRO_DE_2026));
        return pedido;
    }

    private Pedido pedidoSalvo() {
        Pedido pedido = new Pedido(List.of(DOM_CASMURRO), USUARIO, FormaPagamento.CARTAO, CARTAO, "transacao-1",
                LocalDateTime.now(OUTUBRO_DE_2026));
        pedido.setId("pedido-1");
        return pedido;
    }

    private Pedido pedidoComPagamentoRecusado() {
        Pedido pedido = pedidoSalvo();
        pedido.finalizar("transacao-1", StatusPedido.PAGAMENTO_RECUSADO, "Cartão vencido.",
                LocalDateTime.now(OUTUBRO_DE_2026));
        return pedido;
    }

    private void devolverOPedidoSalvoComId(String id) {
        when(pedidoRepository.save(any(Pedido.class))).thenAnswer(invocacao -> {
            Pedido pedido = invocacao.getArgument(0);
            pedido.setId(id);
            return pedido;
        });
    }

    private void devolverOEventoSalvo() {
        when(eventoService.salvar(any(Evento.class))).thenAnswer(invocacao -> invocacao.getArgument(0));
    }

    private Evento vendaConcluida(Pedido pedido) {
        Pedido copiaDaVenda = new Pedido(List.of(DOM_CASMURRO), USUARIO, FormaPagamento.PIX, null,
                pedido.getTransacaoId(), LocalDateTime.now(OUTUBRO_DE_2026));
        copiaDaVenda.setId(pedido.getId());
        copiaDaVenda.setValorTotal(new BigDecimal("79.80"));
        Evento venda = new Evento(copiaDaVenda, LocalDateTime.now(OUTUBRO_DE_2026));
        venda.setId("evento-da-venda");
        venda.setStatus("SUCESSO");
        venda.setHistorico(List.of(new Historico("ORQUESTRADOR", "SUCESSO", "Saga finalizada com sucesso.",
                LocalDateTime.now(OUTUBRO_DE_2026))));
        return venda;
    }
}
