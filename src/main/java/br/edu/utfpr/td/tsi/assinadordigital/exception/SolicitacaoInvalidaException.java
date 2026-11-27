package br.edu.utfpr.td.tsi.assinadordigital.exception;

/** Dados inválidos ao criar ou operar uma solicitação de assinatura. */
public class SolicitacaoInvalidaException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public SolicitacaoInvalidaException(String mensagem) {
		super(mensagem);
	}
}
