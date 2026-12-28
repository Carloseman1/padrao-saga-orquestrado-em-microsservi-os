package com.livraria.pagamento.mercadopago;

import java.util.function.Supplier;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.livraria.pagamento.mercadopago.dto.OrdemRequest;
import com.livraria.pagamento.mercadopago.dto.OrdemResponse;
import com.livraria.pagamento.mercadopago.exceptions.MercadoPagoException;

@Component
public class MercadoPagoClient {

    private static final String CHAVE_IDEMPOTENCIA = "X-Idempotency-Key";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final HistoricoMercadoPago historico;

    public MercadoPagoClient(RestClient.Builder builder, MercadoPagoProperties propriedades,
                             ObjectMapper objectMapper, HistoricoMercadoPago historico) {
        this.restClient = builder
                .baseUrl(propriedades.urlbase())
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + propriedades.accessToken())
                .build();
        this.objectMapper = objectMapper;
        this.historico = historico;
    }

    public OrdemResponse criarOrdem(OrdemRequest request, String chaveIdempotencia) {
        return executar(OperacaoMercadoPago.CRIAR, chaveIdempotencia, null, () -> restClient.post()
                .uri("/v1/orders")
                .header(CHAVE_IDEMPOTENCIA, chaveIdempotencia)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .toEntity(String.class));
    }

    public OrdemResponse buscarOrdem(String ordemId) {
        return executar(OperacaoMercadoPago.CONSULTAR, null, ordemId, () -> restClient.get()
                .uri("/v1/orders/{id}", ordemId)
                .retrieve()
                .toEntity(String.class));
    }

    public OrdemResponse cancelarOrdem(String ordemId, String chaveIdempotencia) {
        return executar(OperacaoMercadoPago.CANCELAR, null, ordemId, () -> restClient.post()
                .uri("/v1/orders/{id}/cancel", ordemId)
                .header(CHAVE_IDEMPOTENCIA, chaveIdempotencia)
                .retrieve()
                .toEntity(String.class));
    }

    public OrdemResponse reembolsarOrdem(String ordemId, String chaveIdempotencia) {
        return executar(OperacaoMercadoPago.REEMBOLSAR, null, ordemId, () -> restClient.post()
                .uri("/v1/orders/{id}/refund", ordemId)
                .header(CHAVE_IDEMPOTENCIA, chaveIdempotencia)
                .retrieve()
                .toEntity(String.class));
    }

    private OrdemResponse ordemRecusada(RestClientResponseException ex) {
        try {
            JsonNode corpo = objectMapper.readTree(ex.getResponseBodyAsString());
            JsonNode ordem = corpo.has("data") ? corpo.get("data") : corpo;
            if (!ordem.hasNonNull("id") || !ordem.hasNonNull("status")) {
                throw ex;
            }
            return objectMapper.treeToValue(ordem, OrdemResponse.class);
        } catch (JsonProcessingException erroDeLeitura) {
            throw ex;
        }
    }

    private OrdemResponse executar(OperacaoMercadoPago operacao, String transacaoId, String ordemId,
                                   Supplier<ResponseEntity<String>> chamada) {
        try {
            ResponseEntity<String> resposta = chamada.get();
            historico.registrar(operacao, transacaoId, ordemId,
                    resposta.getStatusCode().value(), resposta.getBody());
            return lerOrdem(resposta.getBody());
        } catch (RestClientResponseException ex) {
            historico.registrar(operacao, transacaoId, ordemId,
                    ex.getStatusCode().value(), ex.getResponseBodyAsString());
            return tratarErro(operacao, ex);
        } catch (RestClientException ex) {
            throw new MercadoPagoException("Sem resposta válida do Mercado Pago", true, ex);
        }
    }

    private OrdemResponse lerOrdem(String corpo) {
        try {
            OrdemResponse ordem = corpo == null ? null : objectMapper.readValue(corpo, OrdemResponse.class);
            if (ordem == null) {
                throw new MercadoPagoException("Mercado Pago respondeu sem a ordem", true, null);
            }
            return ordem;
        } catch (JsonProcessingException ex) {
            throw new MercadoPagoException("Resposta do Mercado Pago em formato inesperado", true, ex);
        }
    }

    private OrdemResponse tratarErro(OperacaoMercadoPago operacao, RestClientResponseException erro) {
        try {
            if (operacao == OperacaoMercadoPago.CRIAR
                    && erro.getStatusCode().value() == HttpStatus.PAYMENT_REQUIRED.value()) {
                return ordemRecusada(erro);
            }
            throw erro;
        } catch (RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            boolean incerto = ex.getStatusCode().is5xxServerError()
                    || status == HttpStatus.PAYMENT_REQUIRED.value()
                    || status == HttpStatus.CONFLICT.value()
                    || status == HttpStatus.LOCKED.value();
            throw new MercadoPagoException("Mercado Pago respondeu " + status + " " + codigoDoErro(ex), incerto, ex);
        }
    }

    private String codigoDoErro(RestClientResponseException ex) {
        try {
            return objectMapper.readTree(ex.getResponseBodyAsString()).path("errors").path(0).path("code").asText();
        } catch (JsonProcessingException erroDeLeitura) {
            return "";
        }
    }
}