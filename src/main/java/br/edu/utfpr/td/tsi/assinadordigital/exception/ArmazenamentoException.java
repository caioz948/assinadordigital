package br.edu.utfpr.td.tsi.assinadordigital.exception;

/** Falha ao gravar ou ler o PDF no armazenamento temporário do servidor. */
public class ArmazenamentoException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public ArmazenamentoException(String mensagem, Throwable causa) {
		super(mensagem, causa);
	}
}
