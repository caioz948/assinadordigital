package br.edu.utfpr.td.tsi.assinadordigital.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Solicitação para que um documento seja assinado por um ou mais usuários.
 *
 * <p>
 * Enquanto a solicitação está {@link StatusSolicitacao#PENDENTE}, o PDF fica
 * guardado no armazenamento temporário do servidor e vai sendo reescrito a cada
 * nova assinatura (cada assinatura é acrescentada de forma incremental, sem
 * invalidar as anteriores).
 * </p>
 */
public class SolicitacaoAssinatura {

	private final String id;
	private final String nomeArquivo;
	private final String titulo;
	private final String mensagem;
	private final String solicitanteUsername;
	private final String solicitanteNome;
	private final String solicitanteEmail;
	private final Instant criadoEm;
	private final List<Signatario> signatarios;

	private StatusSolicitacao status;
	private Instant atualizadoEm;

	public SolicitacaoAssinatura(String id, String nomeArquivo, String titulo, String mensagem,
			String solicitanteUsername, String solicitanteNome, String solicitanteEmail, Instant criadoEm,
			Instant atualizadoEm, StatusSolicitacao status, List<Signatario> signatarios) {
		this.id = id;
		this.nomeArquivo = nomeArquivo;
		this.titulo = titulo;
		this.mensagem = mensagem;
		this.solicitanteUsername = Signatario.normalizar(solicitanteUsername);
		this.solicitanteNome = solicitanteNome;
		this.solicitanteEmail = solicitanteEmail;
		this.criadoEm = criadoEm;
		this.atualizadoEm = atualizadoEm != null ? atualizadoEm : criadoEm;
		this.status = status != null ? status : StatusSolicitacao.PENDENTE;
		this.signatarios = new ArrayList<>(signatarios);
	}

	public Optional<Signatario> signatarioDe(String username) {
		return signatarios.stream().filter(signatario -> signatario.ehUsuario(username)).findFirst();
	}

	public boolean ehSolicitante(String username) {
		return !solicitanteUsername.isEmpty() && solicitanteUsername.equals(Signatario.normalizar(username));
	}

	public boolean podeSerVistaPor(String username) {
		return ehSolicitante(username) || signatarioDe(username).isPresent();
	}

	public long totalAssinados() {
		return signatarios.stream().filter(Signatario::assinou).count();
	}

	public boolean todosAssinaram() {
		return !signatarios.isEmpty() && signatarios.stream().allMatch(Signatario::assinou);
	}

	public boolean estaPendente() {
		return status == StatusSolicitacao.PENDENTE;
	}

	/** Indica se o usuário ainda deve assinar este documento. */
	public boolean aguardaAssinaturaDe(String username) {
		return estaPendente() && signatarioDe(username).filter(signatario -> !signatario.assinou()).isPresent();
	}

	public void concluir(Instant momento) {
		this.status = StatusSolicitacao.CONCLUIDA;
		this.atualizadoEm = momento;
	}

	public void cancelar(Instant momento) {
		this.status = StatusSolicitacao.CANCELADA;
		this.atualizadoEm = momento;
	}

	public void registrarAtualizacao(Instant momento) {
		this.atualizadoEm = momento;
	}

	public String getId() {
		return id;
	}

	public String getNomeArquivo() {
		return nomeArquivo;
	}

	public String getTitulo() {
		return titulo;
	}

	public String getMensagem() {
		return mensagem;
	}

	public String getSolicitanteUsername() {
		return solicitanteUsername;
	}

	public String getSolicitanteNome() {
		return solicitanteNome;
	}

	public String getSolicitanteEmail() {
		return solicitanteEmail;
	}

	public Instant getCriadoEm() {
		return criadoEm;
	}

	public Instant getAtualizadoEm() {
		return atualizadoEm;
	}

	public StatusSolicitacao getStatus() {
		return status;
	}

	public List<Signatario> getSignatarios() {
		return Collections.unmodifiableList(signatarios);
	}
}
