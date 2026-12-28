package com.livraria.pagamento.pagamento;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.livraria.pagamento.pagamento.dto.PagamentoResponse;
import com.livraria.pagamento.seguranca.UsuarioAutenticado;

@RestController
@RequestMapping("/api/pagamentos")
public class PagamentoController {

    private final PagamentoService pagamentoService;
    private final UsuarioAutenticado usuarioAutenticado;

    public PagamentoController(PagamentoService pagamentoService, UsuarioAutenticado usuarioAutenticado) {
        this.pagamentoService = pagamentoService;
        this.usuarioAutenticado = usuarioAutenticado;
    }

    @GetMapping("/pedidos/{pedidoId}")
    public PagamentoResponse buscar(@PathVariable String pedidoId) {
        return PagamentoResponse.de(pagamentoService.buscarDoPedido(pedidoId, usuarioAutenticado.id()));
    }
}
