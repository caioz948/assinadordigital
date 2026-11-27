package br.edu.utfpr.td.tsi.assinadordigital.security;

import org.springframework.security.authentication.BadCredentialsException;

public class EmailDeAlunoException extends BadCredentialsException {

	public EmailDeAlunoException() {
		super("Alunos devem entrar com o RA (ex.: 1234567), não com o e-mail @alunos.utfpr.edu.br.");
	}
}
