package com.livraria.estoque.estoque.dto;

import com.livraria.estoque.estoque.Estoque;
import com.livraria.estoque.estoque.SituacaoEstoque;

public record DisponibilidadeDTO(String codigoLivro, SituacaoEstoque situacao, Integer restantes) {

    public static DisponibilidadeDTO de(Estoque estoque) {
        SituacaoEstoque situacao = SituacaoEstoque.de(estoque.getDisponivel());
        Integer restantes = situacao == SituacaoEstoque.DISPONIVEL ? null : Math.max(estoque.getDisponivel(), 0);
        return new DisponibilidadeDTO(estoque.getCodigoLivro(), situacao, restantes);
    }
}
