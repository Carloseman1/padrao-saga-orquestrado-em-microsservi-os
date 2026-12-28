package com.livraria.pagamento.saga;

public record DadosCartao (String token, String bandeira, String tipo, Integer parcelas) {

    @Override
    public String toString() {
        return "DadosCartao[bandeira=" + bandeira + ", tipo=" + tipo + ", parcelas=" + parcelas + "]";
    }
}
