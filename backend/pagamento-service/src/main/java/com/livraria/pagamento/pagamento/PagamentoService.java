package com.livraria.pagamento.pagamento;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.livraria.pagamento.mercadopago.MercadoPagoClient;
import com.livraria.pagamento.mercadopago.MercadoPagoProperties;
import com.livraria.pagamento.mercadopago.MontadorDeOrdem;
import com.livraria.pagamento.mercadopago.MotivoRecusa;
import com.livraria.pagamento.mercadopago.dto.OrdemRequest;
import com.livraria.pagamento.mercadopago.dto.OrdemResponse;
import com.livraria.pagamento.mercadopago.exceptions.MercadoPagoException;
import com.livraria.pagamento.pagamento.exceptions.PagamentoDuplicadoException;
import com.livraria.pagamento.pagamento.exceptions.PagamentoNaoEncontradoException;
import com.livraria.pagamento.saga.ConversorJson;
import com.livraria.pagamento.saga.Evento;
import com.livraria.pagamento.saga.OrquestradorProducer;
import com.livraria.pagamento.saga.Pedido;
import com.livraria.pagamento.saga.StatusSaga;
import com.livraria.pagamento.shared.exception.IErroPadrao;

@Service
public class PagamentoService {

    private static final Logger log = LoggerFactory.getLogger(PagamentoService.class);
    private static final String ORIGEM = "PAGAMENTO_SERVICE";

    private final PagamentoRepository pagamentoRepository;
    private final MercadoPagoClient mercadoPagoClient;
    private final MontadorDeOrdem montadorDeOrdem;
    private final MercadoPagoProperties propriedades;
    private final OrquestradorProducer orquestradorProducer;
    private final ConversorJson conversorJson;
    private final TransactionTemplate transacao;
    private final Clock clock;

    public PagamentoService(PagamentoRepository pagamentoRepository, MercadoPagoClient mercadoPagoClient,
                            MontadorDeOrdem montadorDeOrdem, MercadoPagoProperties propriedades,
                            OrquestradorProducer orquestradorProducer, ConversorJson conversorJson,
                            TransactionTemplate transacao, Clock clock) {
        this.pagamentoRepository = pagamentoRepository;
        this.mercadoPagoClient = mercadoPagoClient;
        this.montadorDeOrdem = montadorDeOrdem;
        this.propriedades = propriedades;
        this.orquestradorProducer = orquestradorProducer;
        this.conversorJson = conversorJson;
        this.transacao = transacao;
        this.clock = clock;
    }

    public Pagamento buscarDoPedido(String pedidoId, Long usuarioId) {
        return pagamentoRepository.findFirstByPedidoIdAndUsuarioIdOrderByCriadoEmDesc(pedidoId, usuarioId)
                .orElseThrow(PagamentoNaoEncontradoException::new);
    }

    public void realizar(Evento evento) {
        try {
            exigirNaoProcessado(evento);
            processar(novoPagamento(evento), evento);
        } catch (PagamentoDuplicadoException ex) {
            log.warn("Mensagem duplicada ignorada: o pagamento do pedido {} na transação {} já foi processado",
                    evento.getPedido().getId(), evento.getTransacaoId());
        }
    }

    public void conferir(Pagamento pagamento) {
        if (emEsperaDeTeste(pagamento)) {
            return;
        }
        OrdemResponse ordem = mercadoPagoClient.buscarOrdem(pagamento.getMpOrdemId());
        ResultadoPagamento resultado = ResultadoPagamento.de(ordem);
        if (resultado == ResultadoPagamento.AGUARDANDO && pagamento.pixVencido(clock.instant())) {
            ordem = mercadoPagoClient.cancelarOrdem(
                    pagamento.getMpOrdemId(), "cancelar-" + pagamento.getTransacaoId());
            resultado = ResultadoPagamento.de(ordem);
        }
        if (resultado == ResultadoPagamento.AGUARDANDO) {
            return;
        }

        Evento evento = conversorJson.paraEvento(pagamento.getEventoPendente());
        registrarResposta(pagamento, ordem);
        if (resultado == ResultadoPagamento.APROVADO) {
            aprovar(pagamento, evento);
        } else if (pagamento.getForma() == FormaPagamento.PIX) {
            expirar(pagamento, evento);
        } else {
            recusar(pagamento, evento, MotivoRecusa.de(ordem));
        }
    }

    public void estornar(Evento evento) {
        Pagamento pagamento = pagamentoRepository
                .findByPedidoIdAndTransacaoId(evento.getPedido().getId(), evento.getTransacaoId())
                .orElse(null);

        if (pagamento == null) {
            responderSemEstorno(evento, "Pagamento não encontrado, não há o que estornar.");
            return;
        }
        if (pagamento.foiRecusado()) {
            responderSemEstorno(evento, "Pagamento recusado, não há o que estornar.");
            return;
        }
        if (pagamento.estornoJaIniciado()) {
            log.warn("Mensagem duplicada ignorada: o estorno da transação {} já foi iniciado",
                    pagamento.getTransacaoId());
            return;
        }

        String mensagem;
        if (reembolsar(pagamento)) {
            pagamento.estornar(agora());
            mensagem = "Estorno do pagamento realizado.";
        } else {
            pagamento.solicitarEstorno(agora());
            mensagem = "Estorno do pagamento solicitado. O valor será devolvido em breve.";
        }

        atualizarTotais(evento.getPedido(), pagamento);
        evento.registrar(ORIGEM, StatusSaga.FALHA, mensagem, agora());
        gravarComResposta(pagamento, evento);
    }

    public void concluirEstorno(Pagamento pagamento) {
        if (reembolsar(pagamento)) {
            pagamento.estornar(agora());
            gravar(() -> pagamentoRepository.save(pagamento));
            log.info("Estorno da transação {} concluído", pagamento.getTransacaoId());
        }
    }

    private boolean reembolsar(Pagamento pagamento) {
        try {
            return pedirReembolso(pagamento).foiReembolsada();
        } catch (MercadoPagoException ex) {
            log.error("Estorno da transação {} não concluído, nova tentativa em breve",
                    pagamento.getTransacaoId(), ex);
            return false;
        }
    }

    private OrdemResponse pedirReembolso(Pagamento pagamento) {
        try {
            return mercadoPagoClient.reembolsarOrdem(
                    pagamento.getMpOrdemId(), "estorno-" + pagamento.getTransacaoId());
        } catch (MercadoPagoException ex) {
            log.warn("Reembolso da transação {} respondeu com erro, conferindo a ordem: {}",
                    pagamento.getTransacaoId(), ex.getMessage());
            return mercadoPagoClient.buscarOrdem(pagamento.getMpOrdemId());
        }
    }

    private void responderSemEstorno(Evento evento, String mensagem) {
        evento.registrar(ORIGEM, StatusSaga.FALHA, mensagem, agora());
        orquestradorProducer.enviar(evento);
    }

    private void processar(Pagamento pagamento, Evento evento) {
        OrdemResponse ordem;
        try {
            pagamento.exigirValorMinimo();
            OrdemRequest request = montadorDeOrdem.montar(pagamento, evento.getPedido());
            ordem = cobrar(request, pagamento.getTransacaoId());
        } catch (MercadoPagoException ex) {
            log.error("Erro ao cobrar no Mercado Pago a transação {}", pagamento.getTransacaoId(), ex);
            if (ex.isResultadoIncerto()) {
                aguardar(pagamento, evento);
                return;
            }
            recusar(pagamento, evento, motivo(ex));
            return;
        } catch (RuntimeException ex) {
            log.error("Erro ao preparar o pagamento da transação {}", pagamento.getTransacaoId(), ex);
            recusar(pagamento, evento, motivo(ex));
            return;
        }

        registrarResposta(pagamento, ordem);
        switch (ResultadoPagamento.de(ordem)) {
            case APROVADO -> aprovar(pagamento, evento);
            case RECUSADO -> recusar(pagamento, evento, MotivoRecusa.de(ordem));
            case AGUARDANDO -> aguardar(pagamento, evento);
        }
    }

    private OrdemResponse cobrar(OrdemRequest request, String transacaoId) {
        try {
            return mercadoPagoClient.criarOrdem(request, transacaoId);
        } catch (MercadoPagoException ex) {
            if (!ex.isResultadoIncerto()) {
                throw ex;
            }
            log.warn("Resultado incerto na transação {}, repetindo com a mesma chave de idempotência", transacaoId);
            return mercadoPagoClient.criarOrdem(request, transacaoId);
        }
    }

    private void registrarResposta(Pagamento pagamento, OrdemResponse ordem) {
        OrdemResponse.Pagamento cobranca = ordem.pagamento().orElse(null);
        if (cobranca == null) {
            pagamento.registrarOrdem(ordem.id(), null, ordem.statusDetalhe());
            return;
        }

        pagamento.registrarOrdem(ordem.id(), cobranca.id(), cobranca.statusDetalhe());
        OrdemResponse.MeioPagamento meio = cobranca.meio();
        if (meio == null) {
            return;
        }

        pagamento.registrarValores(meio.parcelas(), meio.valorParcela(), cobranca.valorPago());
        if (pagamento.getForma() == FormaPagamento.PIX && meio.pixCopiaECola() != null) {
            Instant expiraEm = pagamento.getExpiraEm() == null
                    ? clock.instant().plus(propriedades.pixPrazo())
                    : pagamento.getExpiraEm();
            pagamento.registrarPix(meio.pixCopiaECola(), meio.pixQrBase64(), meio.pixLink(), expiraEm);
        }
    }

    private void aprovar(Pagamento pagamento, Evento evento) {
        pagamento.aprovar(agora());
        evento.registrar(ORIGEM, StatusSaga.SUCESSO, "Pagamento realizado com sucesso.", agora());
        gravarComResposta(pagamento, evento);
    }

    private void recusar(Pagamento pagamento, Evento evento, String motivo) {
        pagamento.recusar(agora());
        evento.registrar(ORIGEM, StatusSaga.ROLLBACK_PENDENTE, "Falha ao realizar o pagamento: " + motivo, agora());
        gravarComResposta(pagamento, evento);
    }

    private void expirar(Pagamento pagamento, Evento evento) {
        pagamento.expirar(agora());
        evento.registrar(ORIGEM, StatusSaga.ROLLBACK_PENDENTE,
                "O Pix expirou sem pagamento. Gere um novo código ou pague com cartão.", agora());
        gravarComResposta(pagamento, evento);
    }

    private void aguardar(Pagamento pagamento, Evento evento) {
        evento.getPedido().setCartao(null);
        pagamento.aguardar(conversorJson.paraJson(evento), agora());
        gravar(() -> pagamentoRepository.save(pagamento));
        log.info("Pagamento da transação {} aguardando confirmação do Mercado Pago", pagamento.getTransacaoId());
    }

    private boolean emEsperaDeTeste(Pagamento pagamento) {
        return pagamento.getForma() == FormaPagamento.PIX
                && agora().isBefore(pagamento.getCriadoEm().plus(propriedades.pixEsperaTeste()));
    }

    private void exigirNaoProcessado(Evento evento) {
        if (pagamentoRepository.existsByPedidoIdAndTransacaoId(evento.getPedido().getId(), evento.getTransacaoId())) {
            throw new PagamentoDuplicadoException();
        }
    }

    private Pagamento novoPagamento(Evento evento) {
        Pedido pedido = evento.getPedido();

        Pagamento pagamento = new Pagamento(
                pedido.getId(),
                evento.getTransacaoId(),
                pedido.calcularQuantidadeTotal(),
                pedido.calcularValorTotal(),
                agora());
        pagamento.identificarComprador(pedido.getUsuarioId(), pedido.getFormaPagamento());

        atualizarTotais(pedido, pagamento);
        return pagamento;
    }

    private void gravarComResposta(Pagamento pagamento, Evento evento) {
        evento.getPedido().setCartao(null);
        gravar(() -> {
            pagamentoRepository.save(pagamento);
            orquestradorProducer.enviar(evento);
        });
    }

    private void gravar(Runnable gravacao) {
        try {
            transacao.executeWithoutResult(status -> gravacao.run());
        } catch (DataIntegrityViolationException ex) {
            throw new PagamentoDuplicadoException();
        }
    }

    private void atualizarTotais(Pedido pedido, Pagamento pagamento) {
        pedido.setValorTotal(pagamento.getValorTotal());
        pedido.setQuantidadeTotal(pagamento.getQuantidadeTotal());
    }

    private String motivo(RuntimeException ex) {
        return ex instanceof IErroPadrao erro ? erro.toErrorDTO().message() : "erro inesperado.";
    }

    private LocalDateTime agora() {
        return LocalDateTime.now(clock);
    }
}