package br.edu.utfpr.td.tsi.assinadordigital.model;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;

/**
 * Usuário convidado a assinar um documento.
 *
 * <p>
 * O {@code username} é o identificador institucional devolvido pela Web API de
 * Usuários da UTFPR e é o que vincula o convite à sessão de quem fizer login.
 * </p>
 */
public class Signatario {

	private final String username;
	private final String nome;
	private final String email;
	private final int ordem;

	private StatusSignatario status;
	private Instant assinadoEm;

	public Signatario(String username, String nome, String email, int ordem) {
		this(username, nome, email, ordem, StatusSignatario.PENDENTE, null);
	}

	public Signatario(String username, String nome, String email, int ordem, StatusSignatario status,
			Instant assinadoEm) {
		this.username = normalizar(username);
		this.nome = nome;
		this.email = email;
		this.ordem = ordem;
		this.status = status != null ? status : StatusSignatario.PENDENTE;
		this.assinadoEm = assinadoEm;
	}

	public static String normalizar(String username) {
		return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
	}

	public boolean ehUsuario(String outroUsername) {
		return !username.isEmpty() && username.equals(normalizar(outroUsername));
	}

	public boolean assinou() {
		return status == StatusSignatario.ASSINADO;
	}

	public void registrarAssinatura(Instant momento) {
		this.status = StatusSignatario.ASSINADO;
		this.assinadoEm = Objects.requireNonNullElseGet(momento, Instant::now);
	}

	public String getUsername() {
		return username;
	}

	public String getNome() {
		return nome;
	}

	public String getEmail() {
		return email;
	}

	public int getOrdem() {
		return ordem;
	}

	public StatusSignatario getStatus() {
		return status;
	}

	public Instant getAssinadoEm() {
		return assinadoEm;
	}
}
