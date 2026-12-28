package com.livraria.pagamento.mercadopago;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.SocketTimeoutException;
import java.time.OffsetDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.client.RestClientTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;

import com.livraria.pagamento.mercadopago.dto.OrdemRequest;
import com.livraria.pagamento.mercadopago.dto.OrdemResponse;
import com.livraria.pagamento.mercadopago.exceptions.MercadoPagoException;

@RestClientTest(MercadoPagoClient.class)
@EnableConfigurationProperties(MercadoPagoProperties.class)
@TestPropertySource(properties = {
        "app.mercadopago.url-base=https://mp.teste",
        "app.mercadopago.access-token=token-de-teste"
})
class MercadoPagoClientTest {

    private static final String ORDERS = "https://mp.teste/v1/orders";

    @Autowired
    private MercadoPagoClient client;

    @Autowired
    private MockRestServiceServer mercadoPago;

    @MockitoBean
    private HistoricoMercadoPago historico;

    @Test
    void cria_a_ordem_no_formato_da_documentacao() {
        mercadoPago.expect(requestTo(ORDERS))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer token-de-teste"))
                .andExpect(header("X-Idempotency-Key", "transacao-1"))
                .andExpect(content().json("""
                        {"type":"online","processing_mode":"automatic","total_amount":"50.00",
                         "external_reference":"transacao-1","payer":{"email":"comprador@testuser.com"},
                         "transactions":{"payments":[{"amount":"50.00","payment_method":
                         {"id":"master","type":"credit_card","token":"token-cartao","installments":3}}]}}
                        """, JsonCompareMode.STRICT))
                .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON).body("""
                        {"id":"ORD1","status":"processed","status_detail":"accredited","campo_novo":1,
                         "transactions":{"payments":[{"id":"PAY1","status":"processed","status_detail":"accredited",
                         "amount":"50.00","paid_amount":"54.30","payment_method":{"id":"master","type":"credit_card",
                         "installments":3,"installment_amount":"18.10"}}]}}
                        """));

        OrdemResponse ordem = client.criarOrdem(ordemNoCartao(), "transacao-1");

        assertThat(ordem.id()).isEqualTo("ORD1");
        assertThat(ordem.statusDetalhe()).isEqualTo("accredited");
        assertThat(ordem.pagamento()).hasValueSatisfying(pagamento -> {
            assertThat(pagamento.id()).isEqualTo("PAY1");
            assertThat(pagamento.valorPago()).isEqualByComparingTo("54.30");
            assertThat(pagamento.meio().valorParcela()).isEqualByComparingTo("18.10");
        });
    }

    @Test
    void le_os_dados_do_pix() {
        mercadoPago.expect(requestTo(ORDERS + "/ORD1")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"id":"ORD1","status":"action_required","status_detail":"waiting_transfer",
                         "transactions":{"payments":[{"id":"PAY1","date_of_expiration":"2027-12-31T10:00:00.000-04:00",
                         "payment_method":{"id":"pix","type":"bank_transfer","qr_code":"copia","qr_code_base64":"img",
                         "ticket_url":"https://link"}}]}}
                        """, MediaType.APPLICATION_JSON));

        OrdemResponse.Pagamento pagamento = client.buscarOrdem("ORD1").pagamento().orElseThrow();

        assertThat(pagamento.meio().pixCopiaECola()).isEqualTo("copia");
        assertThat(pagamento.meio().pixQrBase64()).isEqualTo("img");
        assertThat(pagamento.meio().pixLink()).isEqualTo("https://link");
        assertThat(pagamento.expiraEm().toInstant())
                .isEqualTo(OffsetDateTime.parse("2027-12-31T14:00:00Z").toInstant());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "{\"errors\":[{\"code\":\"failed\"}],\"data\":{\"id\":\"ORD1\",\"status\":\"failed\"}}",
            "{\"id\":\"ORD1\",\"status\":\"failed\"}"
    })
    void cartao_recusado_devolve_a_ordem_em_vez_de_erro(String corpo) {
        mercadoPago.expect(requestTo(ORDERS)).andRespond(withStatus(HttpStatus.PAYMENT_REQUIRED)
                .contentType(MediaType.APPLICATION_JSON).body(corpo));

        OrdemResponse ordem = client.criarOrdem(ordemNoCartao(), "transacao-1");

        assertThat(ordem.id()).isEqualTo("ORD1");
        assertThat(ordem.status()).isEqualTo("failed");
    }

    @ParameterizedTest
    @CsvSource({"400,false", "401,false", "402,true", "409,true", "423,true", "500,true"})
    void erro_informa_se_a_cobranca_pode_ter_acontecido(int status, boolean incerto) {
        mercadoPago.expect(requestTo(ORDERS)).andRespond(withStatus(HttpStatus.valueOf(status))
                .contentType(MediaType.APPLICATION_JSON).body("{\"errors\":[{\"code\":\"codigo_do_erro\"}]}"));

        assertThatThrownBy(() -> client.criarOrdem(ordemNoCartao(), "transacao-1"))
                .isInstanceOfSatisfying(MercadoPagoException.class,
                        ex -> assertThat(ex.isResultadoIncerto()).isEqualTo(incerto))
                .hasMessageContaining("codigo_do_erro");
    }

    @Test
    void timeout_deixa_o_resultado_incerto() {
        mercadoPago.expect(requestTo(ORDERS)).andRespond(withException(new SocketTimeoutException("lento")));

        assertThatThrownBy(() -> client.criarOrdem(ordemNoCartao(), "transacao-1"))
                .isInstanceOfSatisfying(MercadoPagoException.class,
                        ex -> assertThat(ex.isResultadoIncerto()).isTrue());
    }

    @Test
    void reembolso_total_vai_com_o_corpo_vazio() {
        mercadoPago.expect(requestTo(ORDERS + "/ORD1/refund")).andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Idempotency-Key", "estorno-transacao-1")).andExpect(content().string(""))
                .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"id\":\"ORD1\",\"status\":\"refunded\",\"status_detail\":\"refunded\"}"));

        assertThat(client.reembolsarOrdem("ORD1", "estorno-transacao-1").status()).isEqualTo("refunded");
    }

    @Test
    void cancela_a_ordem() {
        mercadoPago.expect(requestTo(ORDERS + "/ORD1/cancel")).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"id\":\"ORD1\",\"status\":\"canceled\"}", MediaType.APPLICATION_JSON));

        assertThat(client.cancelarOrdem("ORD1", "cancelar-transacao-1").status()).isEqualTo("canceled");
    }

    @Test
    void os_segredos_nao_aparecem_no_to_string() {
        assertThat(ordemNoCartao().toString()).doesNotContain("token-cartao");
        assertThat(new MercadoPagoProperties("url", "segredo", "email", "APRO", null, null, null).toString()).doesNotContain("segredo");
    }

    private OrdemRequest ordemNoCartao() {
        return new OrdemRequest("online", "automatic", "50.00", "transacao-1",
                new OrdemRequest.Pagador("comprador@testuser.com", null),
                new OrdemRequest.Transacoes(List.of(new OrdemRequest.Pagamento("50.00",
                        new OrdemRequest.MeioPagamento("master", "credit_card", "token-cartao", 3), null))));
    }
}
