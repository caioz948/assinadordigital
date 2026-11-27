package br.edu.utfpr.td.tsi.assinadordigital.exception;

/** A Web API de Usuários da UTFPR não respondeu à consulta. */
public class ServicoUsuariosIndisponivelException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public ServicoUsuariosIndisponivelException(String mensagem, Throwable causa) {
		super(mensagem, causa);
	}
}
