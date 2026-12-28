package com.livraria.usuario.entrega;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.livraria.usuario.endereco.Endereco;
import com.livraria.usuario.endereco.EnderecoService;
import com.livraria.usuario.entrega.dto.EnderecoEntregaDTO;
import com.livraria.usuario.entrega.dto.EnderecoEntregaRequest;
import com.livraria.usuario.entrega.exceptions.EnderecoEntregaNaoEncontradoException;
import com.livraria.usuario.entrega.exceptions.LimiteDeEnderecosException;
import com.livraria.usuario.shared.exception.CampoObrigatorioException;

@ExtendWith(MockitoExtension.class)
class EnderecoEntregaServiceTest {

    private static final Clock RELOGIO = Clock.fixed(Instant.parse("2026-11-24T10:00:00Z"), ZoneId.of("UTC"));
    private static final Long USUARIO = 7L;
    private static final Long OUTRO_USUARIO = 8L;

    @Mock
    private EnderecoEntregaRepository repository;

    @Mock
    private EnderecoService enderecoService;

    private EnderecoEntregaService service;

    @BeforeEach
    void criarService() {
        service = new EnderecoEntregaService(repository, enderecoService, RELOGIO);
    }

    @Test
    void adiciona_o_segundo_endereco_completando_numero_e_complemento() {
        when(repository.countByUsuarioId(USUARIO)).thenReturn(1L);
        when(enderecoService.resolver("01310-100", null)).thenReturn(enderecoDoCep());
        when(repository.save(any(EnderecoEntrega.class))).thenAnswer(chamada -> chamada.getArgument(0));

        EnderecoEntregaDTO novo = service.adicionar(USUARIO, new EnderecoEntregaRequest("01310-100", " 1000 ", "sala 5", null));

        assertThat(novo.cidade()).isEqualTo("São Paulo");
        assertThat(novo.numero()).isEqualTo("1000");
        assertThat(novo.complemento()).isEqualTo("sala 5");
    }

    @Test
    void terceiro_endereco_e_recusado_sem_consultar_o_cep() {
        when(repository.countByUsuarioId(USUARIO)).thenReturn(2L);

        assertThatThrownBy(() -> service.adicionar(USUARIO, new EnderecoEntregaRequest("01310-100", "1000", null, null)))
                .isInstanceOf(LimiteDeEnderecosException.class);

        verifyNoInteractions(enderecoService);
        verify(repository, never()).save(any());
    }

    @Test
    void endereco_sem_numero_e_recusado() {
        when(repository.countByUsuarioId(USUARIO)).thenReturn(0L);

        assertThatThrownBy(() -> service.adicionar(USUARIO, new EnderecoEntregaRequest("01310-100", " ", null, null)))
                .isInstanceOf(CampoObrigatorioException.class);
    }

    @Test
    void altera_so_o_endereco_do_proprio_usuario() {
        EnderecoEntrega existente = new EnderecoEntrega(USUARIO, enderecoDoCep().completadoCom("1", null),
                LocalDateTime.now(RELOGIO));
        when(repository.findByIdAndUsuarioId(10L, USUARIO)).thenReturn(Optional.of(existente));
        when(enderecoService.resolver("01310-100", null)).thenReturn(enderecoDoCep());
        when(repository.save(existente)).thenReturn(existente);

        EnderecoEntregaDTO alterado = service.alterar(USUARIO, 10L, new EnderecoEntregaRequest("01310-100", "2000", null, null));

        assertThat(alterado.numero()).isEqualTo("2000");
    }

    @Test
    void endereco_de_outro_usuario_responde_como_nao_encontrado() {
        when(repository.findByIdAndUsuarioId(10L, OUTRO_USUARIO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.remover(OUTRO_USUARIO, 10L))
                .isInstanceOf(EnderecoEntregaNaoEncontradoException.class);

        verify(repository, never()).delete(any());
    }

    private Endereco enderecoDoCep() {
        return Endereco.doCep("01310100", "Avenida Paulista", "Bela Vista", "São Paulo", "SP");
    }
}
