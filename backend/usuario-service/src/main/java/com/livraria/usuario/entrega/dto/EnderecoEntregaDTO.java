package com.livraria.usuario.entrega.dto;

import com.livraria.usuario.entrega.EnderecoEntrega;

public record EnderecoEntregaDTO(Long id, String cep, String rua, String numero, String complemento, String bairro,
                                 String cidade, String estado) {

    public static EnderecoEntregaDTO de(EnderecoEntrega endereco) {
        return new EnderecoEntregaDTO(endereco.getId(), endereco.getCep(), endereco.getRua(), endereco.getNumero(),
                endereco.getComplemento(), endereco.getBairro(), endereco.getCidade(), endereco.getEstado());
    }
}
