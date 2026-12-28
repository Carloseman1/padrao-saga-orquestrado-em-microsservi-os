package com.livraria.usuario.entrega;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.livraria.usuario.entrega.dto.EnderecoEntregaDTO;
import com.livraria.usuario.entrega.dto.EnderecoEntregaRequest;
import com.livraria.usuario.seguranca.UsuarioAutenticado;

@RestController
@RequestMapping("/api/usuarios/me/enderecos")
public class EnderecoEntregaController {

    private final EnderecoEntregaService service;
    private final UsuarioAutenticado usuarioAutenticado;

    public EnderecoEntregaController(EnderecoEntregaService service, UsuarioAutenticado usuarioAutenticado) {
        this.service = service;
        this.usuarioAutenticado = usuarioAutenticado;
    }

    @GetMapping
    public List<EnderecoEntregaDTO> listar() {
        return service.listar(usuarioAutenticado.id());
    }

    @PostMapping
    public ResponseEntity<EnderecoEntregaDTO> adicionar(@RequestBody EnderecoEntregaRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.adicionar(usuarioAutenticado.id(), request));
    }

    @PutMapping("/{id}")
    public EnderecoEntregaDTO alterar(@PathVariable Long id, @RequestBody EnderecoEntregaRequest request) {
        return service.alterar(usuarioAutenticado.id(), id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> remover(@PathVariable Long id) {
        service.remover(usuarioAutenticado.id(), id);
        return ResponseEntity.noContent().build();
    }
}
