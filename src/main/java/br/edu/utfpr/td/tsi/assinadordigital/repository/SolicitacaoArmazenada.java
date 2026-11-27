package br.edu.utfpr.td.tsi.assinadordigital.repository;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Formato em que uma solicitação é gravada em disco (arquivo
 * {@code solicitacao.json} dentro da pasta da solicitação).
 *
 * <p>
 * As datas são guardadas como texto ISO-8601 para que o arquivo continue
 * legível e estável independentemente da configuração de serialização da
 * aplicação.
 * </p>
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SolicitacaoArmazenada(
		String id,
		String nomeArquivo,
		String titulo,
		String mensagem,
		String solicitanteUsername,
		String solicitanteNome,
		String solicitanteEmail,
		String criadoEm,
		String atualizadoEm,
		String status,
		List<SignatarioArmazenado> signatarios) {

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record SignatarioArmazenado(String username, String nome, String email, int ordem, String status,
			String assinadoEm) {
	}
}
