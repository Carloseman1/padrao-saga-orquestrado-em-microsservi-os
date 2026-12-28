package com.livraria.pagamento.mercadopago;

import java.util.List;

import org.springframework.stereotype.Component;

import com.livraria.pagamento.mercadopago.dto.OrdemRequest;
import com.livraria.pagamento.pagamento.FormaPagamento;
import com.livraria.pagamento.pagamento.Pagamento;
import com.livraria.pagamento.saga.DadosCartao;
import com.livraria.pagamento.saga.Pedido;

@Component
public class MontadorDeOrdem {

    private static final String TIPO_ONLINE = "online";
    private static final String PROCESSAR_NA_HORA = "automatic";

    private final MercadoPagoProperties propriedades;

    public MontadorDeOrdem(MercadoPagoProperties propriedades) {
        this.propriedades = propriedades;
    }

    public OrdemRequest montar(Pagamento pagamento, Pedido pedido) {
        String valor = pagamento.getValorTotal().toPlainString();
        boolean pix = pagamento.getForma() == FormaPagamento.PIX;

        return new OrdemRequest(
                TIPO_ONLINE,
                PROCESSAR_NA_HORA,
                valor,
                pagamento.getTransacaoId(),
                new OrdemRequest.Pagador(emailDoPagador(pedido),
                        pix ? propriedades.nomePagadorTeste() : null),
                new OrdemRequest.Transacoes(List.of(pix ? pagamentoPix(valor) : pagamentoCartao(valor, pedido.getCartao()))));
    }

    private String emailDoPagador(Pedido pedido) {
        String emailDeTeste = propriedades.emailPagadorTeste();
        return emailDeTeste == null || emailDeTeste.isBlank() ? pedido.getEmailComprador() : emailDeTeste;
    }

    private OrdemRequest.Pagamento pagamentoPix(String valor) {
        return new OrdemRequest.Pagamento(valor,
                new OrdemRequest.MeioPagamento("pix", "bank_transfer", null, null),
                propriedades.pixExpiracao().toString());
    }

    private OrdemRequest.Pagamento pagamentoCartao(String valor, DadosCartao cartao) {
        int parcelas = cartao.parcelas() == null ? 1 : cartao.parcelas();
        return new OrdemRequest.Pagamento(valor,
                new OrdemRequest.MeioPagamento(cartao.bandeira(), cartao.tipo(), cartao.token(), parcelas),
                null);
    }
}