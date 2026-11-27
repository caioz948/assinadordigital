package br.edu.utfpr.td.tsi.assinadordigital.dto;

/**
 * Resultado enxuto da busca de usuários usada pelo autocompletar de
 * signatários: devolve apenas o que a tela precisa exibir e enviar de volta.
 */
public record UsuarioBuscaDTO(String username, String nome, String email, String papel,
		String unidadeOrganizacional) {

	public static UsuarioBuscaDTO de(UsuarioDTO usuario) {
		return new UsuarioBuscaDTO(usuario.username(), usuario.nome(), usuario.email(), usuario.papel(),
				usuario.unidadeOrganizacional());
	}
}
