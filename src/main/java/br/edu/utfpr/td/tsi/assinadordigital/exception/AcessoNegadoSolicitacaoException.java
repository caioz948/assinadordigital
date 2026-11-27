package br.edu.utfpr.td.tsi.assinadordigital.exception;

/** O usuário autenticado não participa da solicitação que tentou acessar. */
public class AcessoNegadoSolicitacaoException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public AcessoNegadoSolicitacaoException(String mensagem) {
		super(mensagem);
	}
}
