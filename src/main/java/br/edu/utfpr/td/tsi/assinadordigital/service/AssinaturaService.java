package br.edu.utfpr.td.tsi.assinadordigital.service;

import br.edu.utfpr.td.tsi.assinadordigital.config.PosicaoAssinaturaProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.security.cert.X509Certificate;

@Service
public class AssinaturaService {

	private static final Logger log = LoggerFactory.getLogger(AssinaturaService.class);

	private final PdfService pdfService;
	private final CertificadoService certificadoService;
	private final DocumentoService documentoService;
	private final PosicaoAssinaturaProperties posicaoPadrao;

	public AssinaturaService(PdfService pdfService, CertificadoService certificadoService,
			DocumentoService documentoService, PosicaoAssinaturaProperties posicaoPadrao) {
		this.pdfService = pdfService;
		this.certificadoService = certificadoService;
		this.documentoService = documentoService;
		this.posicaoPadrao = posicaoPadrao;
	}

	public ResultadoAssinatura assinar(MultipartFile arquivo, DadosAssinante dadosAssinante,
			PosicaoAssinaturaRequest posicaoRequest) {
		byte[] conteudoOriginal = documentoService.carregarPdfValidado(arquivo);

		String nomeOriginalSanitizado = nomeSanitizado(arquivo.getOriginalFilename());
		log.info("Recebendo PDF para assinatura: {} ({} bytes)", nomeOriginalSanitizado, arquivo.getSize());

		byte[] conteudoAssinado = assinarConteudo(conteudoOriginal, dadosAssinante, posicaoRequest);

		String nomeArquivoSaida = gerarNomeArquivoSaida(nomeOriginalSanitizado);
		return new ResultadoAssinatura(conteudoAssinado, nomeArquivoSaida);
	}

	/**
	 * Assina um PDF já carregado em memória.
	 *
	 * <p>
	 * É o ponto usado pela coleta de múltiplas assinaturas: cada signatário
	 * assina o conteúdo que está no armazenamento temporário, e a assinatura é
	 * acrescentada de forma incremental (as anteriores continuam válidas).
	 * </p>
	 */
	public byte[] assinarConteudo(byte[] conteudoOriginal, DadosAssinante dadosAssinante,
			PosicaoAssinaturaRequest posicaoRequest) {
		MaterialAssinatura material = certificadoService.carregarMaterialAssinatura();
		DadosAssinante assinante = StringUtils.hasText(dadosAssinante.nome()) ? dadosAssinante
				: new DadosAssinante(nomeDoCertificado(material), dadosAssinante.cpf(), dadosAssinante.email());
		PosicaoAssinatura posicao = resolverPosicao(posicaoRequest);

		log.info("Iniciando assinatura digital");
		byte[] conteudoAssinado = pdfService.assinar(conteudoOriginal, assinante, material, posicao);
		log.info("Assinatura digital concluída");
		return conteudoAssinado;
	}

	/** Gera o nome do arquivo final a partir do nome original do documento. */
	public String nomeArquivoAssinado(String nomeOriginal) {
		return gerarNomeArquivoSaida(nomeSanitizado(nomeOriginal));
	}

	private PosicaoAssinatura resolverPosicao(PosicaoAssinaturaRequest posicaoRequest) {
		if (posicaoRequest != null && posicaoRequest.temPosicaoCompleta()) {
			int pagina = posicaoRequest.pagina() != null ? posicaoRequest.pagina() : -1;
			return new PosicaoAssinatura(pagina, posicaoRequest.x(), posicaoRequest.y(), posicaoRequest.width(),
					posicaoRequest.height());
		}
		return new PosicaoAssinatura(posicaoPadrao.getPagina(), posicaoPadrao.getX(), posicaoPadrao.getY(),
				posicaoPadrao.getWidth(), posicaoPadrao.getHeight());
	}

	private String nomeDoCertificado(MaterialAssinatura material) {
		if (material.cadeiaCertificados().length > 0
				&& material.cadeiaCertificados()[0] instanceof X509Certificate x509) {
			return NomeCertificado.nomeComum(x509.getSubjectX500Principal());
		}
		return "Assinador Digital UTFPR";
	}

	private String gerarNomeArquivoSaida(String nomeOriginalSanitizado) {
		String base = nomeOriginalSanitizado.toLowerCase(java.util.Locale.ROOT).endsWith(".pdf")
				? nomeOriginalSanitizado.substring(0, nomeOriginalSanitizado.length() - 4)
				: nomeOriginalSanitizado;
		return base + "_assinado.pdf";
	}

	private String nomeSanitizado(String nomeOriginal) {
		String nome = StringUtils.hasText(nomeOriginal) ? nomeOriginal : "documento.pdf";
		return nome.replaceAll("[\\\\/:*?\"<>|]", "_");
	}
}
