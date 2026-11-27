package br.edu.utfpr.td.tsi.assinadordigital.exception;

/** Solicitação inexistente, já removida do armazenamento temporário ou expirada. */
public class SolicitacaoNaoEncontradaException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public SolicitacaoNaoEncontradaException(String mensagem) {
		super(mensagem);
	}
}
