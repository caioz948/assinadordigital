package br.edu.utfpr.td.tsi.assinadordigital.dto;

/** Signatário de uma solicitação, como exibido na interface. */
public record SignatarioDTO(String username, String nome, String email, String status, String statusDescricao,
		String assinadoEm) {
}
