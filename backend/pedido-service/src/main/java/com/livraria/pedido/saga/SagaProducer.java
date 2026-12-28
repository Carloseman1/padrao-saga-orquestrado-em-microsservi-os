package com.livraria.pedido.saga;

import java.time.Clock;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.livraria.pedido.evento.Evento;

@Component
public class SagaProducer {

    private static final Logger log = LoggerFactory.getLogger(SagaProducer.class);

    private final OutboxRepository outboxRepository;
    private final ConversorJson conversorJson;
    private final String topicoInicioSaga;
    private final String topicoOrquestrador;
    private final Clock clock;

    public SagaProducer(OutboxRepository outboxRepository, ConversorJson conversorJson,
                        @Value("${app.kafka.topico.inicio-saga}") String topicoInicioSaga,
                        @Value("${app.kafka.topico.orquestrador}") String topicoOrquestrador, Clock clock) {
        this.outboxRepository = outboxRepository;
        this.conversorJson = conversorJson;
        this.topicoInicioSaga = topicoInicioSaga;
        this.topicoOrquestrador = topicoOrquestrador;
        this.clock = clock;
    }

    public void iniciar(Evento evento) {
        registrar(evento, topicoInicioSaga);
    }

    public void compensar(Evento evento) {
        registrar(evento, topicoOrquestrador);
    }

    private void registrar(Evento evento, String topico) {
        String payload = conversorJson.paraJson(evento);
        log.info("Registrando na outbox o evento da saga do pedido {} (transacao {}) para o topico {}",
                evento.getPedidoId(), evento.getTransacaoId(), topico);
        outboxRepository.save(new MensagemOutbox(
                topico, evento.getPedidoId(), payload, LocalDateTime.now(clock)));
    }
}
