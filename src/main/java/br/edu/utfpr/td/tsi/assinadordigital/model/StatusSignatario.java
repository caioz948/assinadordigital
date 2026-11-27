package br.edu.utfpr.td.tsi.assinadordigital.model;

/** Situação de um signatário dentro de uma solicitação de assinatura. */
public enum StatusSignatario {

	/** Convidado, mas ainda não assinou. */
	PENDENTE("Pendente"),

	/** Já assinou o documento. */
	ASSINADO("Assinado");

	private final String descricao;

	StatusSignatario(String descricao) {
		this.descricao = descricao;
	}

	public String getDescricao() {
		return descricao;
	}
}
