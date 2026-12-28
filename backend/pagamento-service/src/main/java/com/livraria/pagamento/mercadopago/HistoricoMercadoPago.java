package com.livraria.pagamento.mercadopago;

import java.time.Clock;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.TextNode;

@Component
public class HistoricoMercadoPago {

    private static final Logger log = LoggerFactory.getLogger(HistoricoMercadoPago.class);

    private final RespostaMercadoPagoRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public HistoricoMercadoPago(RespostaMercadoPagoRepository repository, ObjectMapper objectMapper, Clock clock) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public void registrar(OperacaoMercadoPago operacao, String transacaoId, String ordemId,
                          int httpStatus, String corpo) {
        try {
            JsonNode json = lerJson(corpo);
            JsonNode ordem = json.has("data") ? json.get("data") : json;
            String idDaOrdem = ordemId == null ? texto(ordem, "id") : ordemId;
            RespostaMercadoPago ultima = idDaOrdem == null ? null
                    : repository.findFirstByOrdemIdOrderByIdDesc(idDaOrdem).orElse(null);

            RespostaMercadoPago nova = new RespostaMercadoPago(
                    transacaoId == null && ultima != null ? ultima.getTransacaoId() : transacaoId,
                    idDaOrdem, operacao, httpStatus,
                    texto(ordem, "status"), texto(ordem, "status_detail"),
                    json.toString(), LocalDateTime.now(clock));

            if (operacao == OperacaoMercadoPago.CONSULTAR && ultima != null && nova.mesmaSituacao(ultima)) {
                return;
            }
            repository.save(nova);
        } catch (RuntimeException ex) {
            log.warn("Não foi possível guardar a resposta do Mercado Pago ({}, ordem {}): {}",
                    operacao, ordemId, ex.toString());
        }
    }

    private JsonNode lerJson(String corpo) {
        String conteudo = corpo == null ? "" : corpo;
        try {
            JsonNode json = objectMapper.readTree(conteudo);
            return json == null || json.isMissingNode() ? TextNode.valueOf(conteudo) : json;
        } catch (JsonProcessingException ex) {
            return TextNode.valueOf(conteudo);
        }
    }

    private String texto(JsonNode json, String campo) {
        return json.path(campo).asText(null);
    }
}
