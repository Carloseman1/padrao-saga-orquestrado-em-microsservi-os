package com.livraria.usuario.entrega.exceptions;

import com.livraria.usuario.shared.exception.ErrorDTO;
import com.livraria.usuario.shared.exception.IErroPadrao;
import org.springframework.http.HttpStatus;

public class EnderecoEntregaNaoEncontradoException extends RuntimeException implements IErroPadrao {

    @Override
    public ErrorDTO toErrorDTO() {
        return new ErrorDTO("ENDERECO_NAO_ENCONTRADO", "Endereço não encontrado.", HttpStatus.NOT_FOUND);
    }
}
