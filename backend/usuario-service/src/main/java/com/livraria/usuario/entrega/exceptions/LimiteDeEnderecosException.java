package com.livraria.usuario.entrega.exceptions;

import com.livraria.usuario.shared.exception.ErrorDTO;
import com.livraria.usuario.shared.exception.IErroPadrao;
import org.springframework.http.HttpStatus;

public class LimiteDeEnderecosException extends RuntimeException implements IErroPadrao {

    @Override
    public ErrorDTO toErrorDTO() {
        return new ErrorDTO("LIMITE_DE_ENDERECOS",
                "Você já tem 2 endereços salvos. Apague um para cadastrar outro.", HttpStatus.CONFLICT);
    }
}
