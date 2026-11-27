package br.edu.utfpr.td.tsi.assinadordigital.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.edu.utfpr.td.tsi.assinadordigital.dto.UsuarioBuscaDTO;
import br.edu.utfpr.td.tsi.assinadordigital.dto.UsuarioDTO;
import br.edu.utfpr.td.tsi.assinadordigital.security.LdapApiClient;

@RestController
@RequestMapping("/api/v1/usuarios")
public class UsuarioController {

	/** Abaixo disso a busca devolve resultados demais para o autocompletar. */
	private static final int TAMANHO_MINIMO_BUSCA = 3;
	private static final int LIMITE_PADRAO = 8;
	private static final int LIMITE_MAXIMO = 25;

	private final LdapApiClient ldapApiClient;

	public UsuarioController(LdapApiClient ldapApiClient) {
		this.ldapApiClient = ldapApiClient;
	}

	@GetMapping("/logado")
	public ResponseEntity<UsuarioDTO> usuarioLogado(@AuthenticationPrincipal UsuarioDTO usuario) {
		return ResponseEntity.ok(usuario);
	}

	/**
	 * Autocompletar de signatários: busca usuários pelo nome na Web API de
	 * Usuários da UTFPR.
	 */
	@GetMapping("/buscar")
	public ResponseEntity<List<UsuarioBuscaDTO>> buscar(
			@RequestParam("nome") String nome,
			@RequestParam(value = "limite", defaultValue = "" + LIMITE_PADRAO) int limite) {

		String termo = nome != null ? nome.trim() : "";
		if (termo.length() < TAMANHO_MINIMO_BUSCA) {
			return ResponseEntity.ok(List.of());
		}

		int quantidade = Math.clamp(limite, 1, LIMITE_MAXIMO);
		List<UsuarioBuscaDTO> usuarios = ldapApiClient.buscarPorNome(termo).stream()
				.filter(usuario -> StringUtils.hasText(usuario.email()))
				.map(UsuarioBuscaDTO::de)
				.distinct()
				.limit(quantidade)
				.toList();

		return ResponseEntity.ok(usuarios);
	}
}
