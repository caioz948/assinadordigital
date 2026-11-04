package br.edu.utfpr.td.tsi.assinadordigital.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.edu.utfpr.td.tsi.assinadordigital.dto.UsuarioDTO;

@RestController
@RequestMapping("/api/v1/usuarios")
public class UsuarioController {

	@GetMapping("/logado")
	public ResponseEntity<UsuarioDTO> usuarioLogado(@AuthenticationPrincipal UsuarioDTO usuario) {
		return ResponseEntity.ok(usuario);
	}
}
