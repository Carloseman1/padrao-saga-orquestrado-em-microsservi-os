package com.livraria.pedido.pedido;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.OptimisticLockingFailureException;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

import com.livraria.pedido.devolucao.Devolucao;
import com.livraria.pedido.devolucao.DevolucaoRepository;
import com.livraria.pedido.devolucao.StatusDevolucao;
import com.livraria.pedido.evento.Evento;
import com.livraria.pedido.evento.EventoRepository;
import com.livraria.pedido.evento.EventoService;
import com.livraria.pedido.evento.Historico;
import com.livraria.pedido.evento.dto.FiltrosEvento;
import com.livraria.pedido.saga.MensagemOutbox;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexInfo;
import com.livraria.pedido.pedido.dto.NovaTentativaRequest;
import com.livraria.pedido.pedido.dto.PedidoRequest;
import com.livraria.pedido.saga.OutboxRepository;

@SpringBootTest
@Testcontainers
class PedidoIntegracaoTest {

    @Container
    @ServiceConnection
    static MongoDBContainer mongo = new MongoDBContainer("mongo:7");

    @Container
    @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer("apache/kafka-native:3.8.1");

    @Autowired
    private PedidoService pedidoService;

    @Autowired
    private OutboxRepository outboxRepository;

    @Autowired
    private PedidoRepository pedidoRepository;

    @Autowired
    private EventoService eventoService;

    @Autowired
    private EventoRepository eventoRepository;

    @Autowired
    private DevolucaoRepository devolucaoRepository;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Test
    void segunda_tentativa_lida_antes_da_primeira_ser_gravada_e_recusada_pelo_banco() {
        Pedido pedido = pedidoService.criar(new PedidoRequest(
                List.of(new ItemPedido(new Livro("DOM_CASMURRO", new BigDecimal("39.90")), 1)),
                FormaPagamento.CARTAO, cartao("token-1"), null), 7L, "leitor@livraria.com");
        Pedido recusado = pedidoRepository.findById(pedido.getId()).orElseThrow();
        recusado.finalizar(recusado.getTransacaoId(), StatusPedido.PAGAMENTO_RECUSADO, "Cartão vencido.",
                LocalDateTime.now());
        pedidoRepository.save(recusado);

        Pedido segundoClique = pedidoRepository.findById(pedido.getId()).orElseThrow();
        pedidoService.tentarDeNovo(pedido.getId(), new NovaTentativaRequest(FormaPagamento.PIX, null), 7L, "leitor@livraria.com");
        segundoClique.novaTentativa(FormaPagamento.CARTAO, cartao("token-3"), "transacao-do-segundo-clique");

        assertThatThrownBy(() -> pedidoRepository.save(segundoClique))
                .isInstanceOf(OptimisticLockingFailureException.class);

        Pedido gravado = pedidoRepository.findById(pedido.getId()).orElseThrow();
        assertThat(gravado.getStatus()).isEqualTo(StatusPedido.PROCESSANDO);
        assertThat(gravado.getFormaPagamento()).isEqualTo(FormaPagamento.PIX);
        assertThat(gravado.getTentativas()).singleElement()
                .satisfies(tentativa -> assertThat(tentativa.resultado()).isEqualTo(StatusPedido.PAGAMENTO_RECUSADO));
    }

    @Test
    void pedido_novo_inicia_a_saga_pela_outbox_com_o_pedido_como_chave() {
        try (Consumer<String, String> inicioSaga = consumidor("inicio-saga")) {
            Pedido pedido = pedidoService.criar(new PedidoRequest(
                    List.of(new ItemPedido(new Livro("DOM_CASMURRO", new BigDecimal("39.90")), 1)),
                FormaPagamento.CARTAO, cartao("token-1"), null), 7L, "leitor@livraria.com");

            List<ConsumerRecord<String, String>> recebidas = new ArrayList<>();
            await().atMost(Duration.ofSeconds(60)).until(() -> {
                inicioSaga.poll(Duration.ofMillis(500)).forEach(recebidas::add);
                return recebidas.stream().anyMatch(registro -> pedido.getId().equals(registro.key()));
            });

            await().atMost(Duration.ofSeconds(30)).until(() -> outboxRepository.findAll().stream()
                    .filter(mensagem -> mensagem.getChave().equals(pedido.getId()))
                    .allMatch(mensagem -> mensagem.getEnviadoEm() != null));
            assertThat(outboxRepository.findAll()).filteredOn(mensagem -> mensagem.getChave().equals(pedido.getId()))
                    .hasSize(1);
        }
    }

    @Test
    void devolucao_tem_registro_e_evento_proprios_e_mantem_o_evento_da_venda() {
        Pedido pedido = pedidoService.criar(new PedidoRequest(
                List.of(new ItemPedido(new Livro("DOM_CASMURRO", new BigDecimal("39.90")), 1)),
                FormaPagamento.PIX, null, null), 7L, "leitor@livraria.com");
        Evento venda = eventoService.buscar(new FiltrosEvento(pedido.getId(), null), 7L);
        venda.getPedido().setValorTotal(new BigDecimal("39.90"));
        encerrar(venda, "SUCESSO");

        pedidoService.devolver(pedido.getId(), 7L);

        Evento daDevolucao = eventoService.buscar(new FiltrosEvento(pedido.getId(), null), 7L);
        assertThat(daDevolucao.getId()).isNotEqualTo(venda.getId());
        assertThat(daDevolucao.getTransacaoId()).isEqualTo(venda.getTransacaoId());
        encerrar(daDevolucao, "FALHA");

        assertThat(eventoRepository.findById(venda.getId()).orElseThrow().getStatus()).isEqualTo("SUCESSO");
        assertThat(pedidoRepository.findById(pedido.getId()).orElseThrow().getStatus())
                .isEqualTo(StatusPedido.DEVOLVIDO);
        Devolucao devolucao = devolucaoRepository.findByPedidoId(pedido.getId()).orElseThrow();
        assertThat(devolucao.getStatus()).isEqualTo(StatusDevolucao.CONCLUIDA);
        assertThat(devolucao.getValor()).isEqualByComparingTo("39.90");
        assertThat(devolucao.getConcluidaEm()).isNotNull();
    }

    @Test
    void indices_sao_criados_ao_iniciar() {
        assertThat(mongoTemplate.indexOps(Pedido.class).getIndexInfo()).hasSize(2);
        assertThat(mongoTemplate.indexOps(Evento.class).getIndexInfo()).hasSize(4);
        assertThat(mongoTemplate.indexOps(MensagemOutbox.class).getIndexInfo()).hasSize(2);
        assertThat(mongoTemplate.indexOps(Devolucao.class).getIndexInfo())
                .hasSize(3)
                .anyMatch(IndexInfo::isUnique);
    }

    private void encerrar(Evento evento, String status) {
        List<Historico> historico = evento.getHistorico() == null
                ? new ArrayList<>() : new ArrayList<>(evento.getHistorico());
        historico.add(new Historico("ORQUESTRADOR", status, "Fim.", LocalDateTime.now()));
        evento.setHistorico(historico);
        evento.setStatus(status);
        eventoService.notificarFim(evento);
    }

    private DadosCartao cartao(String token) {
        return new DadosCartao(token, "master", "credit_card", 1);
    }

    private Consumer<String, String> consumidor(String topico) {
        Consumer<String, String> consumidor = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "teste-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class));
        consumidor.subscribe(List.of(topico));
        return consumidor;
    }
}
