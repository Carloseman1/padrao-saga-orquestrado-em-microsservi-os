package com.livraria.pedido.pedido;

public record DadosCartao(String token, String bandeira, String tipo, Integer parcelas) {

    public boolean temToken() {
        return token != null && !token.isBlank();
    }

    @Override
    public String toString() {
        return "DadosCartao[bandeira=" + bandeira + ", tipo=" + tipo + ", parcelas=" + parcelas + "]";
    }
}
