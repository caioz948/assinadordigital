package br.edu.utfpr.td.tsi.assinadordigital.repository;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;

import br.edu.utfpr.td.tsi.assinadordigital.config.ArmazenamentoProperties;
import br.edu.utfpr.td.tsi.assinadordigital.exception.ArmazenamentoException;
import br.edu.utfpr.td.tsi.assinadordigital.model.Signatario;
import br.edu.utfpr.td.tsi.assinadordigital.model.SolicitacaoAssinatura;
import br.edu.utfpr.td.tsi.assinadordigital.model.StatusSignatario;
import br.edu.utfpr.td.tsi.assinadordigital.model.StatusSolicitacao;
import jakarta.annotation.PostConstruct;
import tools.jackson.databind.json.JsonMapper;

/**
 * Armazenamento temporário das solicitações de assinatura.
 *
 * <p>
 * Cada solicitação vive em uma pasta própria dentro de
 * {@code assinatura.armazenamento.diretorio}:
 * </p>
 *
 * <pre>
 * &lt;diretorio&gt;/&lt;id&gt;/documento.pdf     - PDF em coleta, reescrito a cada assinatura
 * &lt;diretorio&gt;/&lt;id&gt;/solicitacao.json  - metadados (signatários, status, datas)
 * </pre>
 *
 * <p>
 * Os metadados também ficam em memória para consulta rápida, mas o disco é a
 * fonte da verdade: ao subir, a aplicação recarrega as solicitações que ainda
 * estavam em coleta. O PDF nunca é mantido em memória entre requisições.
 * </p>
 */
@Repository
public class SolicitacaoAssinaturaRepository {

	private static final Logger log = LoggerFactory.getLogger(SolicitacaoAssinaturaRepository.class);

	private static final String ARQUIVO_PDF = "documento.pdf";
	private static final String ARQUIVO_METADADOS = "solicitacao.json";

	private final ArmazenamentoProperties propriedades;
	private final JsonMapper jsonMapper;
	private final Map<String, SolicitacaoAssinatura> emMemoria = new ConcurrentHashMap<>();

	public SolicitacaoAssinaturaRepository(ArmazenamentoProperties propriedades, JsonMapper jsonMapper) {
		this.propriedades = propriedades;
		this.jsonMapper = jsonMapper;
	}

	@PostConstruct
	void carregarDoDisco() {
		Path raiz = raiz();
		try {
			Files.createDirectories(raiz);
		} catch (IOException e) {
			throw new ArmazenamentoException("Não foi possível preparar o armazenamento temporário de documentos.", e);
		}

		try (Stream<Path> pastas = Files.list(raiz)) {
			pastas.filter(Files::isDirectory).forEach(this::carregarPasta);
		} catch (IOException e) {
			log.error("Não foi possível listar o armazenamento temporário em {}: {}", raiz, e.getMessage());
		}

		log.info("Armazenamento temporário em {} ({} solicitação(ões) recuperada(s))", raiz, emMemoria.size());
	}

	private void carregarPasta(Path pasta) {
		Path metadados = pasta.resolve(ARQUIVO_METADADOS);
		if (!Files.isRegularFile(metadados)) {
			return;
		}
		try {
			SolicitacaoArmazenada armazenada = jsonMapper.readValue(Files.readAllBytes(metadados),
					SolicitacaoArmazenada.class);
			emMemoria.put(armazenada.id(), paraModelo(armazenada));
		} catch (IOException | RuntimeException e) {
			log.warn("Ignorando solicitação ilegível em {}: {}", pasta, e.getMessage());
		}
	}

	public void salvar(SolicitacaoAssinatura solicitacao) {
		Path pasta = pastaDe(solicitacao.getId());
		byte[] json = jsonMapper.writeValueAsBytes(paraArmazenamento(solicitacao));
		try {
			Files.createDirectories(pasta);
			Path temporario = pasta.resolve(ARQUIVO_METADADOS + ".tmp");
			Files.write(temporario, json);
			Files.move(temporario, pasta.resolve(ARQUIVO_METADADOS), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			throw new ArmazenamentoException("Não foi possível gravar a solicitação de assinatura.", e);
		}
		emMemoria.put(solicitacao.getId(), solicitacao);
	}

	/** Grava (ou regrava) o PDF que está em coleta de assinaturas. */
	public void gravarPdf(String id, byte[] conteudo) {
		Path pasta = pastaDe(id);
		try {
			Files.createDirectories(pasta);
			Path temporario = pasta.resolve(ARQUIVO_PDF + ".tmp");
			Files.write(temporario, conteudo);
			Files.move(temporario, pasta.resolve(ARQUIVO_PDF), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			throw new ArmazenamentoException("Não foi possível guardar o documento no servidor.", e);
		}
	}

	public byte[] lerPdf(String id) {
		try {
			return Files.readAllBytes(pastaDe(id).resolve(ARQUIVO_PDF));
		} catch (IOException e) {
			throw new ArmazenamentoException("Não foi possível recuperar o documento guardado no servidor.", e);
		}
	}

	public boolean possuiPdf(String id) {
		return Files.isRegularFile(pastaDe(id).resolve(ARQUIVO_PDF));
	}

	public Optional<SolicitacaoAssinatura> buscarPorId(String id) {
		if (id == null || id.isBlank()) {
			return Optional.empty();
		}
		return Optional.ofNullable(emMemoria.get(id));
	}

	public List<SolicitacaoAssinatura> listarTodas() {
		return emMemoria.values().stream()
				.sorted(Comparator.comparing(SolicitacaoAssinatura::getCriadoEm).reversed())
				.toList();
	}

	/** Remove a solicitação e todo o seu conteúdo temporário do servidor. */
	public void remover(String id) {
		emMemoria.remove(id);
		Path pasta = pastaDe(id);
		if (!Files.exists(pasta)) {
			return;
		}
		try (Stream<Path> conteudo = Files.walk(pasta)) {
			List<Path> caminhos = new ArrayList<>(conteudo.toList());
			caminhos.sort(Comparator.reverseOrder());
			for (Path caminho : caminhos) {
				Files.deleteIfExists(caminho);
			}
		} catch (IOException e) {
			log.warn("Não foi possível remover o armazenamento temporário de {}: {}", id, e.getMessage());
		}
	}

	private Path raiz() {
		return Path.of(propriedades.getDiretorio()).toAbsolutePath().normalize();
	}

	private Path pastaDe(String id) {
		Path raiz = raiz();
		Path pasta = raiz.resolve(id).normalize();
		if (!pasta.startsWith(raiz) || pasta.equals(raiz)) {
			throw new ArmazenamentoException("Identificador de solicitação inválido: " + id, null);
		}
		return pasta;
	}

	private SolicitacaoArmazenada paraArmazenamento(SolicitacaoAssinatura solicitacao) {
		List<SolicitacaoArmazenada.SignatarioArmazenado> signatarios = solicitacao.getSignatarios().stream()
				.map(signatario -> new SolicitacaoArmazenada.SignatarioArmazenado(
						signatario.getUsername(),
						signatario.getNome(),
						signatario.getEmail(),
						signatario.getOrdem(),
						signatario.getStatus().name(),
						texto(signatario.getAssinadoEm())))
				.toList();

		return new SolicitacaoArmazenada(
				solicitacao.getId(),
				solicitacao.getNomeArquivo(),
				solicitacao.getTitulo(),
				solicitacao.getMensagem(),
				solicitacao.getSolicitanteUsername(),
				solicitacao.getSolicitanteNome(),
				solicitacao.getSolicitanteEmail(),
				texto(solicitacao.getCriadoEm()),
				texto(solicitacao.getAtualizadoEm()),
				solicitacao.getStatus().name(),
				signatarios);
	}

	private SolicitacaoAssinatura paraModelo(SolicitacaoArmazenada armazenada) {
		List<Signatario> signatarios = new ArrayList<>();
		List<SolicitacaoArmazenada.SignatarioArmazenado> origem = armazenada.signatarios() != null
				? armazenada.signatarios()
				: List.of();
		for (SolicitacaoArmazenada.SignatarioArmazenado signatario : origem) {
			signatarios.add(new Signatario(
					signatario.username(),
					signatario.nome(),
					signatario.email(),
					signatario.ordem(),
					StatusSignatario.valueOf(signatario.status()),
					instante(signatario.assinadoEm())));
		}

		return new SolicitacaoAssinatura(
				armazenada.id(),
				armazenada.nomeArquivo(),
				armazenada.titulo(),
				armazenada.mensagem(),
				armazenada.solicitanteUsername(),
				armazenada.solicitanteNome(),
				armazenada.solicitanteEmail(),
				instante(armazenada.criadoEm()),
				instante(armazenada.atualizadoEm()),
				StatusSolicitacao.valueOf(armazenada.status()),
				signatarios);
	}

	private static String texto(Instant instante) {
		return instante == null ? null : instante.toString();
	}

	private static Instant instante(String texto) {
		return texto == null || texto.isBlank() ? null : Instant.parse(texto);
	}
}
