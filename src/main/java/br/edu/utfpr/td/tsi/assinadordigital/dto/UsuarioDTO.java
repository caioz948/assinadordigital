package br.edu.utfpr.td.tsi.assinadordigital.dto;

import java.io.Serializable;

import org.springframework.security.core.AuthenticatedPrincipal;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record UsuarioDTO(String username, String nome, String email, String cpf, String papel,
		String unidadeOrganizacional, String codigoPessoalUtpr, String cidade)
		implements AuthenticatedPrincipal, Serializable {

	@Override
	@JsonIgnore
	public String getName() {
		return username;
	}
}
