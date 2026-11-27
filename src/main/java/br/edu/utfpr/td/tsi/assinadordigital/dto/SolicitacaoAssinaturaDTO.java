package br.edu.utfpr.td.tsi.assinadordigital.dto;

import java.util.List;

/**
 * Solicitação de assinatura como exibida na interface (painel de notificações,
 * lista de solicitações criadas e tela de assinatura).
 */
public record SolicitacaoAssinaturaDTO(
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
		String statusDescricao,
		List<SignatarioDTO> signatarios,
		int totalSignatarios,
		int totalAssinados,
		boolean aguardaMinhaAssinatura,
		boolean souSolicitante) {
}
