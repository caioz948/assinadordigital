package br.edu.utfpr.td.tsi.assinadordigital.service;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import br.edu.utfpr.td.tsi.assinadordigital.config.ArmazenamentoProperties;
import br.edu.utfpr.td.tsi.assinadordigital.dto.NovaSolicitacaoRequest;
import br.edu.utfpr.td.tsi.assinadordigital.dto.SignatarioDTO;
import br.edu.utfpr.td.tsi.assinadordigital.dto.SignatarioRequest;
import br.edu.utfpr.td.tsi.assinadordigital.dto.SolicitacaoAssinaturaDTO;
import br.edu.utfpr.td.tsi.assinadordigital.dto.UsuarioDTO;
import br.edu.utfpr.td.tsi.assinadordigital.exception.AcessoNegadoSolicitacaoException;
import br.edu.utfpr.td.tsi.assinadordigital.exception.SolicitacaoInvalidaException;
import br.edu.utfpr.td.tsi.assinadordigital.exception.SolicitacaoNaoEncontradaException;
import br.edu.utfpr.td.tsi.assinadordigital.model.Signatario;
import br.edu.utfpr.td.tsi.assinadordigital.model.SolicitacaoAssinatura;
import br.edu.utfpr.td.tsi.assinadordigital.model.StatusSolicitacao;
import br.edu.utfpr.td.tsi.assinadordigital.repository.SolicitacaoAssinaturaRepository;
import br.edu.utfpr.td.tsi.assinadordigital.security.LdapApiClient;

/**
 * Gerenciamento das solicitações de múltiplas assinaturas.
 *
 * <p>
 * Fluxo: o solicitante envia o PDF e a lista de signatários; o documento é
 * guardado no armazenamento temporário do servidor e cada convidado recebe uma
 * notificação (painel na interface e e-mail). Conforme os convidados assinam, a
 * assinatura é acrescentada ao mesmo arquivo, de forma incremental. Quando o
 * último signatário assina, a solicitação é concluída e o PDF fica disponível
 * para download.
 * </p>
 */
@Service
public class SolicitacaoAssinaturaService {

	private static final Logger log = LoggerFactory.getLogger(SolicitacaoAssinaturaService.class);

	private static final int MAXIMO_SIGNATARIOS = 20;
	private static final DateTimeFormatter FORMATO_EXIBICAO = DateTimeFormatter
			.ofPattern("dd/MM/yyyy HH:mm", new Locale.Builder().setLanguage("pt").setRegion("BR").build())
			.withZone(ZoneId.systemDefault());

	private final SolicitacaoAssinaturaRepository repositorio;
	private final DocumentoService documentoService;
	private final AssinaturaService assinaturaService;
	private final NotificacaoEmailService notificacaoService;
	private final LdapApiClient ldapApiClient;
	private final ArmazenamentoProperties armazenamentoProperties;

	public SolicitacaoAssinaturaService(SolicitacaoAssinaturaRepository repositorio, DocumentoService documentoService,
			AssinaturaService assinaturaService, NotificacaoEmailService notificacaoService, LdapApiClient ldapApiClient,
			ArmazenamentoProperties armazenamentoProperties) {
		this.repositorio = repositorio;
		this.documentoService = documentoService;
		this.assinaturaService = assinaturaService;
		this.notificacaoService = notificacaoService;
		this.ldapApiClient = ldapApiClient;
		this.armazenamentoProperties = armazenamentoProperties;
	}

	// ------------------------------------------------------------------
	// Criação
	// ------------------------------------------------------------------

	public SolicitacaoAssinaturaDTO criar(MultipartFile arquivo, NovaSolicitacaoRequest requisicao,
			UsuarioDTO solicitante) {
		byte[] conteudo = documentoService.carregarPdfValidado(arquivo);
		List<Signatario> signatarios = resolverSignatarios(requisicao);

		String id = UUID.randomUUID().toString();
		Instant agora = Instant.now();

		SolicitacaoAssinatura solicitacao = new SolicitacaoAssinatura(
				id,
				nomeSanitizado(arquivo.getOriginalFilename()),
				textoOuNulo(requisicao.titulo()),
				textoOuNulo(requisicao.mensagem()),
				solicitante.username(),
				solicitante.nome(),
				solicitante.email(),
				agora,
				agora,
				StatusSolicitacao.PENDENTE,
				signatarios);

		repositorio.gravarPdf(id, conteudo);
		repositorio.salvar(solicitacao);

		log.info("Solicitação {} criada por {} com {} signatário(s)", id, solicitante.username(), signatarios.size());
		signatarios.forEach(signatario -> notificacaoService.notificarConvite(solicitacao, signatario));

		return paraDTO(solicitacao, solicitante.username());
	}

	private List<Signatario> resolverSignatarios(NovaSolicitacaoRequest requisicao) {
		List<SignatarioRequest> informados = requisicao != null && requisicao.signatarios() != null
				? requisicao.signatarios()
				: List.of();

		if (informados.isEmpty()) {
			throw new SolicitacaoInvalidaException("Informe ao menos um signatário para o documento.");
		}
		if (informados.size() > MAXIMO_SIGNATARIOS) {
			throw new SolicitacaoInvalidaException(
					"É possível convidar no máximo " + MAXIMO_SIGNATARIOS + " signatários por documento.");
		}

		List<Signatario> signatarios = new ArrayList<>();
		Set<String> jaIncluidos = new LinkedHashSet<>();

		for (SignatarioRequest informado : informados) {
			String nome = textoOuNulo(informado.nome());
			String email = textoOuNulo(informado.email());

			if (nome == null) {
				throw new SolicitacaoInvalidaException("Informe o nome de todos os signatários.");
			}
			if (email == null || !email.contains("@")) {
				throw new SolicitacaoInvalidaException(
						"Informe um e-mail válido para o signatário " + nome + ".");
			}

			String username = resolverUsername(informado, nome, email);
			if (!jaIncluidos.add(username)) {
				throw new SolicitacaoInvalidaException("O signatário " + nome + " foi informado mais de uma vez.");
			}

			signatarios.add(new Signatario(username, nome, email, signatarios.size() + 1));
		}

		return signatarios;
	}

	/**
	 * Descobre o username institucional do signatário.
	 *
	 * <p>
	 * O autocompletar já envia o username escolhido. Quando o usuário digita os
	 * dados manualmente, tentamos localizar o usuário pelo nome na Web API da
	 * UTFPR e, por último, usamos o início do e-mail institucional.
	 * </p>
	 */
	private String resolverUsername(SignatarioRequest informado, String nome, String email) {
		String username = Signatario.normalizar(informado.username());
		if (!username.isEmpty()) {
			return username;
		}

		Optional<UsuarioDTO> encontrado = ldapApiClient.buscarPorNome(nome).stream()
				.filter(usuario -> email.equalsIgnoreCase(usuario.email()))
				.findFirst();
		if (encontrado.isPresent()) {
			return Signatario.normalizar(encontrado.get().username());
		}

		String candidato = Signatario.normalizar(email.substring(0, email.indexOf('@')));
		if (candidato.isEmpty()) {
			throw new SolicitacaoInvalidaException(
					"Não foi possível identificar o usuário institucional de " + nome
							+ ". Selecione o signatário na lista de sugestões.");
		}
		return candidato;
	}

	// ------------------------------------------------------------------
	// Consultas
	// ------------------------------------------------------------------

	/** Documentos que aguardam a assinatura do usuário (painel de notificações). */
	public List<SolicitacaoAssinaturaDTO> listarPendentesDe(UsuarioDTO usuario) {
		return repositorio.listarTodas().stream()
				.filter(solicitacao -> solicitacao.aguardaAssinaturaDe(usuario.username()))
				.sorted(Comparator.comparing(SolicitacaoAssinatura::getCriadoEm))
				.map(solicitacao -> paraDTO(solicitacao, usuario.username()))
				.toList();
	}

	/** Solicitações criadas pelo usuário. */
	public List<SolicitacaoAssinaturaDTO> listarCriadasPor(UsuarioDTO usuario) {
		return repositorio.listarTodas().stream()
				.filter(solicitacao -> solicitacao.ehSolicitante(usuario.username()))
				.map(solicitacao -> paraDTO(solicitacao, usuario.username()))
				.toList();
	}

	public SolicitacaoAssinaturaDTO buscar(String id, UsuarioDTO usuario) {
		return paraDTO(carregarComAcesso(id, usuario), usuario.username());
	}

	/** PDF guardado no servidor, para pré-visualização de quem participa. */
	public byte[] conteudoAtual(String id, UsuarioDTO usuario) {
		SolicitacaoAssinatura solicitacao = carregarComAcesso(id, usuario);
		if (!repositorio.possuiPdf(solicitacao.getId())) {
			throw new SolicitacaoNaoEncontradaException("O documento não está mais disponível no servidor.");
		}
		return repositorio.lerPdf(solicitacao.getId());
	}

	/** Documento final, disponível depois que todos assinaram. */
	public ResultadoAssinatura baixarDocumentoFinal(String id, UsuarioDTO usuario) {
		SolicitacaoAssinatura solicitacao = carregarComAcesso(id, usuario);
		if (solicitacao.getStatus() != StatusSolicitacao.CONCLUIDA) {
			throw new SolicitacaoInvalidaException("O documento ainda não recebeu todas as assinaturas.");
		}
		byte[] conteudo = repositorio.lerPdf(solicitacao.getId());
		return new ResultadoAssinatura(conteudo, assinaturaService.nomeArquivoAssinado(solicitacao.getNomeArquivo()));
	}

	// ------------------------------------------------------------------
	// Assinatura e cancelamento
	// ------------------------------------------------------------------

	public SolicitacaoAssinaturaDTO assinar(String id, UsuarioDTO usuario, PosicaoAssinaturaRequest posicao) {
		SolicitacaoAssinatura solicitacao = carregarComAcesso(id, usuario);

		// Cada assinatura reescreve o mesmo arquivo: duas assinaturas simultâneas
		// na mesma solicitação precisam ser serializadas.
		synchronized (solicitacao) {
			if (!solicitacao.estaPendente()) {
				throw new SolicitacaoInvalidaException("Esta solicitação não está mais aguardando assinaturas.");
			}

			Signatario signatario = solicitacao.signatarioDe(usuario.username())
					.orElseThrow(() -> new AcessoNegadoSolicitacaoException(
							"Você não foi convidado a assinar este documento."));

			if (signatario.assinou()) {
				throw new SolicitacaoInvalidaException("Você já assinou este documento.");
			}

			byte[] conteudoAtual = repositorio.lerPdf(solicitacao.getId());
			DadosAssinante dados = new DadosAssinante(usuario.nome(), usuario.cpf(), usuario.email());
			byte[] conteudoAssinado = assinaturaService.assinarConteudo(conteudoAtual, dados, posicao);

			repositorio.gravarPdf(solicitacao.getId(), conteudoAssinado);

			Instant agora = Instant.now();
			signatario.registrarAssinatura(agora);
			if (solicitacao.todosAssinaram()) {
				solicitacao.concluir(agora);
			} else {
				solicitacao.registrarAtualizacao(agora);
			}
			repositorio.salvar(solicitacao);

			log.info("Solicitação {}: {} assinou ({}/{})", solicitacao.getId(), usuario.username(),
					solicitacao.totalAssinados(), solicitacao.getSignatarios().size());

			if (solicitacao.getStatus() == StatusSolicitacao.CONCLUIDA) {
				notificacaoService.notificarConclusao(solicitacao);
			} else {
				notificacaoService.notificarAssinaturaRegistrada(solicitacao, signatario);
			}

			return paraDTO(solicitacao, usuario.username());
		}
	}

	/** Cancela a coleta e apaga o documento do armazenamento temporário. */
	public void cancelar(String id, UsuarioDTO usuario) {
		SolicitacaoAssinatura solicitacao = carregarComAcesso(id, usuario);
		if (!solicitacao.ehSolicitante(usuario.username())) {
			throw new AcessoNegadoSolicitacaoException("Apenas quem criou a solicitação pode cancelá-la.");
		}
		if (solicitacao.getStatus() == StatusSolicitacao.CONCLUIDA) {
			throw new SolicitacaoInvalidaException("O documento já foi concluído e não pode ser cancelado.");
		}

		solicitacao.cancelar(Instant.now());
		notificacaoService.notificarCancelamento(solicitacao);
		repositorio.remover(solicitacao.getId());
		log.info("Solicitação {} cancelada por {}", solicitacao.getId(), usuario.username());
	}

	/** Remove do servidor uma solicitação concluída que o usuário já baixou. */
	public void descartar(String id, UsuarioDTO usuario) {
		SolicitacaoAssinatura solicitacao = carregarComAcesso(id, usuario);
		if (!solicitacao.ehSolicitante(usuario.username())) {
			throw new AcessoNegadoSolicitacaoException("Apenas quem criou a solicitação pode removê-la.");
		}
		repositorio.remover(solicitacao.getId());
		log.info("Solicitação {} removida do armazenamento por {}", solicitacao.getId(), usuario.username());
	}

	// ------------------------------------------------------------------
	// Limpeza do armazenamento temporário
	// ------------------------------------------------------------------

	/**
	 * Remove do servidor as solicitações que passaram do prazo: as pendentes há
	 * mais de {@code assinatura.armazenamento.validade} e as concluídas há mais
	 * de {@code assinatura.armazenamento.validade-concluida}.
	 */
	@Scheduled(fixedDelayString = "${assinatura.armazenamento.intervalo-limpeza:1h}",
			initialDelayString = "${assinatura.armazenamento.intervalo-limpeza:1h}")
	public void limparExpiradas() {
		Instant agora = Instant.now();
		Duration validadePendente = armazenamentoProperties.getValidade();
		Duration validadeConcluida = armazenamentoProperties.getValidadeConcluida();

		int removidas = 0;
		for (SolicitacaoAssinatura solicitacao : repositorio.listarTodas()) {
			boolean pendenteExpirada = solicitacao.estaPendente()
					&& solicitacao.getCriadoEm().plus(validadePendente).isBefore(agora);
			boolean concluidaExpirada = !solicitacao.estaPendente()
					&& solicitacao.getAtualizadoEm().plus(validadeConcluida).isBefore(agora);

			if (pendenteExpirada || concluidaExpirada) {
				repositorio.remover(solicitacao.getId());
				removidas++;
			}
		}

		if (removidas > 0) {
			log.info("Limpeza do armazenamento temporário: {} solicitação(ões) expirada(s) removida(s)", removidas);
		}
	}

	// ------------------------------------------------------------------
	// Apoio
	// ------------------------------------------------------------------

	private SolicitacaoAssinatura carregarComAcesso(String id, UsuarioDTO usuario) {
		SolicitacaoAssinatura solicitacao = repositorio.buscarPorId(id)
				.orElseThrow(() -> new SolicitacaoNaoEncontradaException(
						"Solicitação de assinatura não encontrada ou já removida do servidor."));

		if (!solicitacao.podeSerVistaPor(usuario.username())) {
			throw new AcessoNegadoSolicitacaoException("Você não tem acesso a esta solicitação de assinatura.");
		}
		return solicitacao;
	}

	private SolicitacaoAssinaturaDTO paraDTO(SolicitacaoAssinatura solicitacao, String usernameAtual) {
		List<SignatarioDTO> signatarios = solicitacao.getSignatarios().stream()
				.map(signatario -> new SignatarioDTO(
						signatario.getUsername(),
						signatario.getNome(),
						signatario.getEmail(),
						signatario.getStatus().name(),
						signatario.getStatus().getDescricao(),
						formatar(signatario.getAssinadoEm())))
				.toList();

		return new SolicitacaoAssinaturaDTO(
				solicitacao.getId(),
				solicitacao.getNomeArquivo(),
				solicitacao.getTitulo(),
				solicitacao.getMensagem(),
				solicitacao.getSolicitanteUsername(),
				solicitacao.getSolicitanteNome(),
				solicitacao.getSolicitanteEmail(),
				formatar(solicitacao.getCriadoEm()),
				formatar(solicitacao.getAtualizadoEm()),
				solicitacao.getStatus().name(),
				solicitacao.getStatus().getDescricao(),
				signatarios,
				signatarios.size(),
				(int) solicitacao.totalAssinados(),
				solicitacao.aguardaAssinaturaDe(usernameAtual),
				solicitacao.ehSolicitante(usernameAtual));
	}

	private static String formatar(Instant instante) {
		return instante == null ? null : FORMATO_EXIBICAO.format(instante);
	}

	private static String textoOuNulo(String valor) {
		return StringUtils.hasText(valor) ? valor.trim() : null;
	}

	private static String nomeSanitizado(String nomeOriginal) {
		String nome = StringUtils.hasText(nomeOriginal) ? nomeOriginal : "documento.pdf";
		return nome.replaceAll("[\\\\/:*?\"<>|]", "_");
	}
}
