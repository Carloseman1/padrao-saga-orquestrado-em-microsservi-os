package com.livraria.pedido.pedido.dto;

import com.livraria.pedido.pedido.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record PedidoResponse(String id, StatusPedido status, String motivo, List<ItemPedido> itens,
                             BigDecimal valorTotal, FormaPagamento formaPagamento, String transacaoId,
                             LocalDateTime criadoEm, List<Tentativa> tentativas, EnderecoEntrega enderecoEntrega) {

    public static PedidoResponse de(Pedido pedido) {
        return new PedidoResponse(pedido.getId(), pedido.getStatus(), pedido.getMotivo(), pedido.getItens(),
                pedido.getValorTotal(), pedido.getFormaPagamento(), pedido.getTransacaoId(), pedido.getCriadoEm(),
                pedido.getTentativas(), pedido.getEnderecoEntrega());
    }
}
