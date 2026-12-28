package com.livraria.pagamento.mercadopago.exceptions;

import org.springframework.http.HttpStatus;

import com.livraria.pagamento.shared.exception.ErrorDTO;
import com.livraria.pagamento.shared.exception.IErroPadrao;

public class MercadoPagoException extends RuntimeException implements IErroPadrao {

    private final boolean resultadoIncerto;

    public MercadoPagoException(String detalhe, boolean resultadoIncerto, Throwable causa) {
        super(detalhe, causa);
        this.resultadoIncerto = resultadoIncerto;
    }

    public boolean isResultadoIncerto() {
        return resultadoIncerto;
    }

    @Override
    public ErrorDTO toErrorDTO() {
        return new ErrorDTO("PROVEDOR_DE_PAGAMENTO_INDISPONIVEL",
                "Não foi possível processar o pagamento agora. Tente novamente em instantes.",
                HttpStatus.BAD_GATEWAY);
    }
}