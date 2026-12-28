package com.livraria.pedido.pedido;

import java.time.LocalDateTime;

public record Tentativa(String transacaoId,FormaPagamento forma, StatusPedido resultado, String motivo,
                        LocalDateTime finalizadoEm) {
}
