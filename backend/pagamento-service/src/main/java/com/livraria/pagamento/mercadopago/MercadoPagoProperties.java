package com.livraria.pagamento.mercadopago;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.mercadopago")
public record MercadoPagoProperties(String urlbase, String accessToken, String emailPagadorTeste, String nomePagadorTeste,
                                    Duration pixExpiracao, Duration pixPrazo, Duration pixEsperaTeste) {
    @Override
    public String toString() {
        return  "MercadoPagoProperties[urlbase=" + urlbase + "]";
    }
}
