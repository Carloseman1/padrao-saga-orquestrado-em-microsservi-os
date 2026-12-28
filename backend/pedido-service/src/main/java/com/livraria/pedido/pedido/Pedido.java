package com.livraria.pedido.pedido;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.livraria.pedido.pedido.exceptions.CartaoNaoInformadoException;
import com.livraria.pedido.pedido.exceptions.FormaPagamentoNaoInformadaException;
import com.livraria.pedido.pedido.exceptions.DevolucaoNaoPermitidaException;
import com.livraria.pedido.pedido.exceptions.TentativaNaoPermitidaException;
import lombok.AccessLevel;
import lombok.Setter;
import lombok.ToString;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Transient;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

import com.livraria.pedido.pedido.exceptions.PedidoSemItensException;

import lombok.Data;
import lombok.EqualsAndHashCode;

@Document(collection = "pedido")
@Data
@EqualsAndHashCode(of = "id")
public class Pedido {

    @Id
    private String id;
    private List<ItemPedido> itens;
    private Long usuarioId;
    private String emailComprador;

    private FormaPagamento formaPagamento;

    @Transient
    @Setter(AccessLevel.NONE)
    @ToString.Exclude
    private DadosCartao cartao;

    private String transacaoId;
    @Field(targetType = FieldType.DECIMAL128)
    private BigDecimal valorTotal;
    private int quantidadeTotal;
    private LocalDateTime criadoEm;

    @JsonIgnore
    private EnderecoEntrega enderecoEntrega;

    @JsonIgnore
    @Setter(AccessLevel.NONE)
    private StatusPedido status;

    @JsonIgnore
    @Setter(AccessLevel.NONE)
    private String motivo;

    @JsonIgnore
    @Setter(AccessLevel.NONE)
    private List<Tentativa> tentativas;

    @Version
    @JsonIgnore
    @Setter(AccessLevel.NONE)
    private Long versao;

    protected Pedido() {
    }

    public Pedido(List<ItemPedido> itens, Long usuarioId,FormaPagamento formaPagamento, DadosCartao cartao,
                  String transacaoId, LocalDateTime criadoEm) {

        if (itens == null || itens.isEmpty()) {
            throw new PedidoSemItensException();
        }

        exigirPagamentoValido(formaPagamento, cartao);

        this.itens = itens;
        this.usuarioId = usuarioId;
        this.formaPagamento = formaPagamento;
        this.cartao = cartao;
        this.transacaoId = transacaoId;
        this.valorTotal = BigDecimal.ZERO;
        this.criadoEm = criadoEm;
        this.status = StatusPedido.PROCESSANDO;
        this.tentativas = new ArrayList<>();
    }

    public boolean finalizar(String transacaoDaSaga, StatusPedido resultado, String motivo,
                             LocalDateTime agora){
        if(!transacaoId.equals(transacaoDaSaga) || status != StatusPedido.PROCESSANDO){
            return  false;
        }

        this.status = resultado;
        this.motivo = motivo;
        this.tentativas.add(new Tentativa(transacaoId, formaPagamento, resultado, motivo, agora));
        return true;
    }

    public void novaTentativa(FormaPagamento novaForma, DadosCartao novoCartao,
                              String novaTransacaoId){

        if(status != StatusPedido.PAGAMENTO_RECUSADO){
            throw new TentativaNaoPermitidaException();
        }

        exigirPagamentoValido(novaForma, novoCartao);

        this.formaPagamento = novaForma;
        this.cartao = novoCartao;
        this.transacaoId = novaTransacaoId;
        this.status = StatusPedido.PROCESSANDO;
        this.motivo = null;
    }

    public void solicitarDevolucao() {
        if (status != StatusPedido.CONCLUIDO || formaPagamento == null) {
            throw new DevolucaoNaoPermitidaException();
        }
        this.status = StatusPedido.DEVOLVENDO;
    }

    public boolean concluirDevolucao(String transacaoDaSaga) {
        if (!transacaoId.equals(transacaoDaSaga) || status != StatusPedido.DEVOLVENDO) {
            return false;
        }
        this.status = StatusPedido.DEVOLVIDO;
        return true;
    }

    private static void exigirPagamentoValido( FormaPagamento forma, DadosCartao cartao) {

        if (forma == null) {
            throw new FormaPagamentoNaoInformadaException();
        }

        if(forma == FormaPagamento.CARTAO && (cartao == null || !cartao.temToken())) {
            throw new CartaoNaoInformadoException();
        }
    }
}
