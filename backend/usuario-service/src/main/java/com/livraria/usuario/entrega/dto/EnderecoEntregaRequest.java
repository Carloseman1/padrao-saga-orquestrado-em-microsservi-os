package com.livraria.usuario.entrega.dto;

import com.livraria.usuario.endereco.EnderecoInformado;

public record EnderecoEntregaRequest(String cep, String numero, String complemento, EnderecoInformado enderecoInformado) {
}
