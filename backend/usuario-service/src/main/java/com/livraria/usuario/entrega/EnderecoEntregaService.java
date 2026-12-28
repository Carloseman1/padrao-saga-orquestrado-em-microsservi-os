package com.livraria.usuario.entrega;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.livraria.usuario.endereco.Endereco;
import com.livraria.usuario.endereco.EnderecoService;
import com.livraria.usuario.entrega.dto.EnderecoEntregaDTO;
import com.livraria.usuario.entrega.dto.EnderecoEntregaRequest;
import com.livraria.usuario.entrega.exceptions.EnderecoEntregaNaoEncontradoException;
import com.livraria.usuario.entrega.exceptions.LimiteDeEnderecosException;
import com.livraria.usuario.shared.exception.CampoObrigatorioException;

@Service
public class EnderecoEntregaService {

    static final int LIMITE_POR_USUARIO = 2;

    private final EnderecoEntregaRepository repository;
    private final EnderecoService enderecoService;
    private final Clock clock;

    public EnderecoEntregaService(EnderecoEntregaRepository repository, EnderecoService enderecoService, Clock clock) {
        this.repository = repository;
        this.enderecoService = enderecoService;
        this.clock = clock;
    }

    public List<EnderecoEntregaDTO> listar(Long usuarioId) {
        return repository.findAllByUsuarioIdOrderByCriadoEmAsc(usuarioId).stream()
                .map(EnderecoEntregaDTO::de)
                .toList();
    }

    @Transactional
    public EnderecoEntregaDTO adicionar(Long usuarioId, EnderecoEntregaRequest request) {
        if (repository.countByUsuarioId(usuarioId) >= LIMITE_POR_USUARIO) {
            throw new LimiteDeEnderecosException();
        }

        EnderecoEntrega novo = new EnderecoEntrega(usuarioId, enderecoDo(request), LocalDateTime.now(clock));
        return EnderecoEntregaDTO.de(repository.save(novo));
    }

    @Transactional
    public EnderecoEntregaDTO alterar(Long usuarioId, Long id, EnderecoEntregaRequest request) {
        EnderecoEntrega endereco = doUsuario(usuarioId, id);
        endereco.alterar(enderecoDo(request));
        return EnderecoEntregaDTO.de(repository.save(endereco));
    }

    @Transactional
    public void remover(Long usuarioId, Long id) {
        repository.delete(doUsuario(usuarioId, id));
    }

    private EnderecoEntrega doUsuario(Long usuarioId, Long id) {
        return repository.findByIdAndUsuarioId(id, usuarioId)
                .orElseThrow(EnderecoEntregaNaoEncontradoException::new);
    }

    private Endereco enderecoDo(EnderecoEntregaRequest request) {
        if (request.numero() == null || request.numero().isBlank()) {
            throw new CampoObrigatorioException("número do endereço");
        }

        String complemento = request.complemento() == null || request.complemento().isBlank()
                ? null
                : request.complemento().trim();

        return enderecoService.resolver(request.cep(), request.enderecoInformado())
                .completadoCom(request.numero().trim(), complemento);
    }
}
