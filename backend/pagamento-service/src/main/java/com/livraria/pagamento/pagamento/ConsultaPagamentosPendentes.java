package com.livraria.pagamento.pagamento;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ConsultaPagamentosPendentes {

    private static final Logger log = LoggerFactory.getLogger(ConsultaPagamentosPendentes.class);

    private final PagamentoRepository pagamentoRepository;
    private final PagamentoService pagamentoService;

    public ConsultaPagamentosPendentes(PagamentoRepository pagamentoRepository, PagamentoService pagamentoService) {
        this.pagamentoRepository = pagamentoRepository;
        this.pagamentoService = pagamentoService;
    }

    @Scheduled(fixedDelayString = "${app.mercadopago.intervalo-consulta-ms}")
    public void consultar() {
        for (Pagamento pagamento : pagamentoRepository
                .findAllByStatusAndMpOrdemIdIsNotNullOrderByCriadoEmAsc(StatusPagamento.AGUARDANDO_PAGAMENTO)) {
            try {
                pagamentoService.conferir(pagamento);
            } catch (RuntimeException ex) {
                log.warn("Não foi possível conferir o pagamento da transação {}, nova tentativa no próximo ciclo: {}",
                        pagamento.getTransacaoId(), ex.toString());
            }
        }
    }

    @Scheduled(fixedDelayString = "${app.mercadopago.intervalo-estorno-ms}")
    public void concluirEstornos() {
        for (Pagamento pagamento : pagamentoRepository
                .findAllByStatusAndMpOrdemIdIsNotNullOrderByCriadoEmAsc(StatusPagamento.ESTORNO_PENDENTE)) {
            try {
                pagamentoService.concluirEstorno(pagamento);
            } catch (RuntimeException ex) {
                log.warn("Não foi possível concluir o estorno da transação {}, nova tentativa no próximo ciclo: {}",
                        pagamento.getTransacaoId(), ex.toString());
            }
        }
    }
}
