package com.livraria.pedido.pedido.dto;

import java.util.List;

import com.livraria.pedido.pedido.DadosCartao;
import com.livraria.pedido.pedido.EnderecoEntrega;
import com.livraria.pedido.pedido.FormaPagamento;
import com.livraria.pedido.pedido.ItemPedido;

public record PedidoRequest(List<ItemPedido> itens, FormaPagamento formaPagamento, DadosCartao cartao,
                            EnderecoEntrega enderecoEntrega) {
}
