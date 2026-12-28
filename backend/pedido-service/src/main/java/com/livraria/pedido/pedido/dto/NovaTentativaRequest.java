package com.livraria.pedido.pedido.dto;

import com.livraria.pedido.pedido.DadosCartao;
import com.livraria.pedido.pedido.FormaPagamento;

public record NovaTentativaRequest(FormaPagamento formaPagamento, DadosCartao cartao) {
}
