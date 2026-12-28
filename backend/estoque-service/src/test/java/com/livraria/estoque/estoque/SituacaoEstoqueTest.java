package com.livraria.estoque.estoque;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.livraria.estoque.estoque.dto.DisponibilidadeDTO;

class SituacaoEstoqueTest {

    @Test
    void sem_unidades_esta_esgotado() {
        assertThat(SituacaoEstoque.de(0)).isEqualTo(SituacaoEstoque.ESGOTADO);
    }

    @Test
    void ate_cinco_unidades_sao_as_ultimas() {
        assertThat(SituacaoEstoque.de(1)).isEqualTo(SituacaoEstoque.ULTIMAS_UNIDADES);
        assertThat(SituacaoEstoque.de(5)).isEqualTo(SituacaoEstoque.ULTIMAS_UNIDADES);
    }

    @Test
    void acima_de_cinco_unidades_esta_disponivel() {
        assertThat(SituacaoEstoque.de(6)).isEqualTo(SituacaoEstoque.DISPONIVEL);
    }

    @Test
    void nas_ultimas_unidades_informa_quantas_restam() {
        DisponibilidadeDTO disponibilidade = DisponibilidadeDTO.de(new Estoque("KAFKA", 2));

        assertThat(disponibilidade.situacao()).isEqualTo(SituacaoEstoque.ULTIMAS_UNIDADES);
        assertThat(disponibilidade.restantes()).isEqualTo(2);
    }

    @Test
    void com_estoque_folgado_nao_revela_a_quantidade() {
        DisponibilidadeDTO disponibilidade = DisponibilidadeDTO.de(new Estoque("SAPIENS", 12));

        assertThat(disponibilidade.restantes()).isNull();
    }

    @Test
    void esgotado_informa_zero() {
        assertThat(DisponibilidadeDTO.de(new Estoque("HEAD_FIRST", 0)).restantes()).isZero();
    }
}
