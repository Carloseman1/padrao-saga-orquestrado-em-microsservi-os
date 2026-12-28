package com.livraria.usuario.endereco;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.livraria.usuario.endereco.exceptions.CepNaoEncontradoException;
import com.livraria.usuario.integracao.viacep.ViaCepClient;
import com.livraria.usuario.integracao.viacep.ViaCepResponse;
import com.livraria.usuario.integracao.viacep.exceptions.ViaCepIndisponivelException;
import com.livraria.usuario.integracao.viacep.exceptions.ViaCepRespostaInesperadaException;
import com.livraria.usuario.integracao.viacep.exceptions.ViaCepTimeoutException;

@Service
public class EnderecoService {

    private final ViaCepClient viaCepClient;

    private static final Logger log = LoggerFactory.getLogger(EnderecoService.class);

    public EnderecoService(ViaCepClient viaCepClient){
        this.viaCepClient = viaCepClient;
    }

    public Endereco buscar(String cepInformado){
        Cep cep = new Cep(cepInformado);

        ViaCepResponse resposta = viaCepClient.consultar(cep.valor());

        if(resposta == null || resposta.naoEncontrado()){
            throw new CepNaoEncontradoException();
        }

        if(!resposta.temCidadeEEstado()){
            throw new ViaCepRespostaInesperadaException();
        }

        return Endereco.doCep(
                cep.valor(),
                resposta.logradouro(),
                resposta.bairro(),
                resposta.localidade(),
                resposta.uf());
    }

    public Endereco resolver(String cepInformado, EnderecoInformado informado) {
        try {
            return buscar(cepInformado);
        } catch (ViaCepIndisponivelException | ViaCepTimeoutException ex) {
            if (informado == null || !informado.completo()) {
                throw ex;
            }

            log.warn("Consulta de CEP indisponível; usando o endereço informado pelo cliente");
            return Endereco.doCep(new Cep(cepInformado).valor(), informado.rua().trim(), informado.bairro().trim(),
                    informado.cidade().trim(), informado.estado().trim().toUpperCase());
        }
    }
}
