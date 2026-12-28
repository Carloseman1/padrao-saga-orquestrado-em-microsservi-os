package com.livraria.pedido.pedido.exceptions;

import com.livraria.pedido.shared.exception.ErrorDTO;
import com.livraria.pedido.shared.exception.IErroPadrao;
import org.springframework.http.HttpStatus;

public class FormaPagamentoNaoInformadaException extends RuntimeException implements IErroPadrao {
    @Override
    public ErrorDTO toErrorDTO() {
        return new ErrorDTO("FORMA_PAGAMENTO_NAO_INFORMADA",
                "Escolha a forma de pagamento: Cartao ou Pix.", HttpStatus.BAD_REQUEST);
    }
}
