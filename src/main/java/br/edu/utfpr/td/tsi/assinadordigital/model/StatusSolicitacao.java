package br.edu.utfpr.td.tsi.assinadordigital.model;

/** Situação de uma solicitação de assinatura. */
public enum StatusSolicitacao {

	/** Ainda existem signatários que não assinaram. */
	PENDENTE("Aguardando assinaturas"),

	/** Todos os signatários assinaram o documento. */
	CONCLUIDA("Concluída"),

	/** O solicitante cancelou a coleta de assinaturas. */
	CANCELADA("Cancelada");

	private final String descricao;

	StatusSolicitacao(String descricao) {
		this.descricao = descricao;
	}

	public String getDescricao() {
		return descricao;
	}
}
