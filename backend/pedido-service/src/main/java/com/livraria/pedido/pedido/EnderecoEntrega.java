package com.livraria.pedido.pedido;

public record EnderecoEntrega(String cep, String rua, String numero, String complemento, String bairro, String cidade,
                              String estado) {
}
