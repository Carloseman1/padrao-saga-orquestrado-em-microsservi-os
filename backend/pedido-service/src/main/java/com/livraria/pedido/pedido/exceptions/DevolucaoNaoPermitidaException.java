package com.livraria.pedido.pedido.exceptions;

import com.livraria.pedido.shared.exception.ErrorDTO;
import com.livraria.pedido.shared.exception.IErroPadrao;
import org.springframework.http.HttpStatus;

public class DevolucaoNaoPermitidaException extends RuntimeException implements IErroPadrao {

    @Override
    public ErrorDTO toErrorDTO() {
        return new ErrorDTO("DEVOLUCAO_NAO_PERMITIDA",
                "Só é possível devolver um pedido concluído.", HttpStatus.CONFLICT);
    }
}