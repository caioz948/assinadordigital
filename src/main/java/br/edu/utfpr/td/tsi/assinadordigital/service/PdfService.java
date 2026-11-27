package br.edu.utfpr.td.tsi.assinadordigital.service;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.cert.X509Certificate;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collection;
import java.util.HexFormat;
import java.util.List;

import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.SignatureOptions;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.visible.PDVisibleSigProperties;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.visible.PDVisibleSignDesigner;
import org.bouncycastle.asn1.ASN1InputStream;
import org.bouncycastle.asn1.cms.ContentInfo;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.SignerInformation;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import br.edu.utfpr.td.tsi.assinadordigital.config.EtiquetaAssinaturaProperties;
import br.edu.utfpr.td.tsi.assinadordigital.exception.ArquivoInvalidoException;
import br.edu.utfpr.td.tsi.assinadordigital.exception.AssinaturaDigitalException;
import br.edu.utfpr.td.tsi.assinadordigital.exception.PdfInvalidoException;

@Service
public class PdfService {

	private static final Logger log = LoggerFactory.getLogger(PdfService.class);
	private static final byte[] ASSINATURA_PDF = "%PDF-".getBytes(StandardCharsets.US_ASCII);
	private static final int ESCALA_IMAGEM = 4;
	private static final int TAMANHO_FONTE_MINIMO = 6;
	private static final String CAMINHO_LOGO = "static/img/logo-utfpr.png";
	private static final int TAMANHO_HASH_EXIBIDO = 16;
	private static final Color COR_DOURADA = new Color(229, 160, 0);
	private static final Color COR_TEXTO = new Color(40, 40, 40);
	private static final String EMISSOR_DESCONHECIDO = "Emissor não identificado";

	private final EtiquetaAssinaturaProperties etiquetaProperties;
	private final BufferedImage logo;

	public PdfService(EtiquetaAssinaturaProperties etiquetaProperties) {
		this.etiquetaProperties = etiquetaProperties;
		this.logo = carregarLogo();
	}

	private static BufferedImage carregarLogo() {
		try (InputStream entrada = new ClassPathResource(CAMINHO_LOGO).getInputStream()) {
			return ImageIO.read(entrada);
		} catch (IOException e) {
			log.warn("Logo da etiqueta não encontrado em {}; a etiqueta será gerada sem logo", CAMINHO_LOGO);
			return null;
		}
	}

	public int validarConteudo(byte[] conteudo) {
		if (!iniciaComAssinaturaPdf(conteudo)) {
			throw new ArquivoInvalidoException("Formato inválido. O arquivo enviado deve ser um PDF.");
		}

		try (PDDocument documento = Loader.loadPDF(conteudo)) {
			if (documento.getNumberOfPages() == 0) {
				throw new PdfInvalidoException(
						"Erro ao processar a estrutura do PDF. O arquivo pode estar corrompido.");
			}
			return documento.getNumberOfPages();
		} catch (IOException e) {
			throw new PdfInvalidoException("Erro ao processar a estrutura do PDF. O arquivo pode estar corrompido.", e);
		}
	}

	private boolean iniciaComAssinaturaPdf(byte[] conteudo) {
		if (conteudo.length < ASSINATURA_PDF.length) {
			return false;
		}
		for (int i = 0; i < ASSINATURA_PDF.length; i++) {
			if (conteudo[i] != ASSINATURA_PDF[i]) {
				return false;
			}
		}
		return true;
	}

	public byte[] assinar(byte[] pdfOriginal, DadosAssinante assinante, MaterialAssinatura material,
			PosicaoAssinatura posicaoSolicitada) {
		try (PDDocument documento = Loader.loadPDF(pdfOriginal)) {
			int indicePagina = calcularIndicePagina(posicaoSolicitada.pagina(), documento.getNumberOfPages());
			PDPage pagina = documento.getPage(indicePagina);
			PosicaoAssinatura posicao = ajustarAosLimitesDaPagina(posicaoSolicitada, pagina.getMediaBox());

			PDSignature assinatura = new PDSignature();
			assinatura.setFilter(PDSignature.FILTER_ADOBE_PPKLITE);
			assinatura.setSubFilter(PDSignature.SUBFILTER_ADBE_PKCS7_DETACHED);
			assinatura.setName(assinante.nome());
			assinatura.setReason("Assinatura digital via Assinador Digital UTFPR");
			assinatura.setSignDate(Calendar.getInstance());

			byte[] imagemEtiqueta = gerarImagemEtiqueta(assinante, assinatura.getSignDate(), hashResumido(pdfOriginal),
					posicao);

			float yAPartirDoTopo = pagina.getMediaBox().getHeight() - posicao.y() - posicao.height();

			PDVisibleSignDesigner designer = new PDVisibleSignDesigner(documento,
					new ByteArrayInputStream(imagemEtiqueta), indicePagina + 1);
			designer.xAxis(posicao.x()).yAxis(yAPartirDoTopo).width(posicao.width()).height(posicao.height())
					.adjustForRotation();

			PDVisibleSigProperties propriedadesVisuais = new PDVisibleSigProperties();
			propriedadesVisuais.signerName(assinante.nome()).signatureReason(assinatura.getReason()).preferredSize(0)
					.page(indicePagina + 1).visualSignEnabled(true).setPdVisibleSignature(designer).buildSignature();

			SignatureOptions opcoes = new SignatureOptions();
			opcoes.setVisualSignature(propriedadesVisuais.getVisibleSignature());
			opcoes.setPage(indicePagina);

			documento.addSignature(assinatura, new PdfSignatureService(material), opcoes);

			ByteArrayOutputStream saida = new ByteArrayOutputStream();
			documento.saveIncremental(saida);
			return saida.toByteArray();
		} catch (IOException e) {
			throw new AssinaturaDigitalException("Não foi possível realizar a assinatura digital.", e);
		}
	}

	private int calcularIndicePagina(int pagina, int totalPaginas) {
		if (pagina <= 0 || pagina > totalPaginas) {
			return totalPaginas - 1;
		}
		return pagina - 1;
	}

	private PosicaoAssinatura ajustarAosLimitesDaPagina(PosicaoAssinatura posicao, PDRectangle mediaBox) {
		float larguraPagina = mediaBox.getWidth();
		float alturaPagina = mediaBox.getHeight();

		float largura = clamp(posicao.width(), 1f, larguraPagina);
		float altura = clamp(posicao.height(), 1f, alturaPagina);
		float x = clamp(posicao.x(), 0f, Math.max(0f, larguraPagina - largura));
		float y = clamp(posicao.y(), 0f, Math.max(0f, alturaPagina - altura));

		return new PosicaoAssinatura(posicao.pagina(), x, y, largura, altura);
	}

	private float clamp(float valor, float minimo, float maximo) {
		if (Float.isNaN(valor)) {
			return minimo;
		}
		return Math.max(minimo, Math.min(valor, maximo));
	}

	private byte[] gerarImagemEtiqueta(DadosAssinante assinante, Calendar dataAssinatura, String hash,
			PosicaoAssinatura posicao) {
		int largura = Math.max(1, Math.round(posicao.width() * ESCALA_IMAGEM));
		int altura = Math.max(1, Math.round(posicao.height() * ESCALA_IMAGEM));

		BufferedImage imagem = new BufferedImage(largura, altura, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = imagem.createGraphics();
		try {
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);

			int arco = ESCALA_IMAGEM * 8;
			float espessuraBorda = ESCALA_IMAGEM * 1.2f;
			int recuoBorda = Math.round(espessuraBorda);
			g.setColor(new Color(255, 255, 255, 240));
			g.fillRoundRect(0, 0, largura - 1, altura - 1, arco, arco);
			g.setColor(COR_DOURADA);
			g.setStroke(new BasicStroke(espessuraBorda, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f,
					new float[] { espessuraBorda * 1.5f, espessuraBorda * 1.8f }, 0f));
			g.drawRoundRect(recuoBorda, recuoBorda, largura - 1 - 2 * recuoBorda, altura - 1 - 2 * recuoBorda, arco,
					arco);

			int padding = Math.max(ESCALA_IMAGEM * 2, Math.round(altura * 0.08f));
			int larguraUtil = largura - (padding * 2);
			int fonteRodape = Math.max(TAMANHO_FONTE_MINIMO, Math.round(altura * 0.10f));
			int alturaRodape = Math.round(fonteRodape * 2.6f);
			int alturaTopo = Math.max(1, altura - (padding * 2) - alturaRodape);

			int xTexto = padding;
			if (logo != null) {
				int alturaLogo = Math.round(alturaTopo * 0.85f);
				int larguraLogo = Math.round(alturaLogo * logo.getWidth() / (float) logo.getHeight());
				int larguraLogoMaxima = Math.round(larguraUtil * 0.42f);
				if (larguraLogo > larguraLogoMaxima) {
					larguraLogo = larguraLogoMaxima;
					alturaLogo = Math.round(larguraLogo * logo.getHeight() / (float) logo.getWidth());
				}
				int yLogo = padding + (alturaTopo - alturaLogo) / 2;
				g.drawImage(logo, padding, yLogo, larguraLogo, alturaLogo, null);
				xTexto = padding + larguraLogo + padding;
			}
			int larguraTexto = largura - padding - xTexto;

			int tamanhoDados = Math.round(altura * 0.11f);
			String cpf = StringUtils.hasText(assinante.cpf()) ? assinante.cpf() : etiquetaProperties.getCpfTeste();

			int y = padding;
			y = desenharTextoComQuebra(g, assinante.nome(), Font.BOLD, Math.round(altura * 0.17f),
					Math.round(altura * 0.12f), COR_DOURADA, larguraTexto, xTexto, y);
			if (StringUtils.hasText(cpf)) {
				y = desenharLinha(g, "CPF: " + formatarCpf(cpf), Font.PLAIN, tamanhoDados, COR_TEXTO, larguraTexto,
						xTexto, y);
			}
			if (StringUtils.hasText(assinante.email())) {
				desenharLinha(g, assinante.email(), Font.PLAIN, tamanhoDados, COR_TEXTO, larguraTexto, xTexto, y);
			}

			String dataFormatada = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss").format(dataAssinatura.getTime());
			int yRodape = padding + alturaTopo;
			yRodape = desenharLinha(g, dataFormatada + " | Hash: " + hash, Font.PLAIN, fonteRodape, COR_TEXTO,
					larguraUtil, padding, yRodape);
			desenharLinha(g, "Validar em: " + etiquetaProperties.getUrlValidacao(), Font.PLAIN, fonteRodape,
					COR_TEXTO, larguraUtil, padding, yRodape);
		} finally {
			g.dispose();
		}

		try {
			ByteArrayOutputStream saida = new ByteArrayOutputStream();
			ImageIO.write(imagem, "png", saida);
			return saida.toByteArray();
		} catch (IOException e) {
			log.error("Erro ao gerar a representação visual da assinatura", e);
			throw new AssinaturaDigitalException("Não foi possível gerar a representação visual da assinatura.", e);
		}
	}

	private String hashResumido(byte[] conteudo) {
		try {
			byte[] hash = MessageDigest.getInstance("SHA-256").digest(conteudo);
			return HexFormat.of().withUpperCase().formatHex(hash).substring(0, TAMANHO_HASH_EXIBIDO);
		} catch (NoSuchAlgorithmException e) {
			throw new AssinaturaDigitalException("Não foi possível calcular o hash do documento.", e);
		}
	}

	static String formatarCpf(String cpf) {
		String digitos = cpf.replaceAll("\\D", "");
		if (digitos.length() != 11) {
			return cpf;
		}
		return digitos.substring(0, 3) + "." + digitos.substring(3, 6) + "." + digitos.substring(6, 9) + "-"
				+ digitos.substring(9);
	}

	private int desenharTextoComQuebra(Graphics2D g, String texto, int estiloFonte, int tamanhoInicial,
			int tamanhoMinimoUmaLinha, Color cor, int larguraDisponivel, int x, int y) {
		for (int tamanho = tamanhoInicial; tamanho >= tamanhoMinimoUmaLinha; tamanho--) {
			FontMetrics metrics = g.getFontMetrics(new Font("SansSerif", estiloFonte, tamanho));
			if (metrics.stringWidth(texto) <= larguraDisponivel) {
				return desenharLinha(g, texto, estiloFonte, tamanho, cor, larguraDisponivel, x, y);
			}
		}

		for (int tamanho = tamanhoMinimoUmaLinha; tamanho >= TAMANHO_FONTE_MINIMO; tamanho--) {
			FontMetrics metrics = g.getFontMetrics(new Font("SansSerif", estiloFonte, tamanho));
			String[] linhas = quebrarEmDuasLinhas(texto, metrics, larguraDisponivel);
			if (linhas != null) {
				int proximoY = desenharLinha(g, linhas[0], estiloFonte, tamanho, cor, larguraDisponivel, x, y);
				return desenharLinha(g, linhas[1], estiloFonte, tamanho, cor, larguraDisponivel, x, proximoY);
			}
		}

		return desenharLinha(g, texto, estiloFonte, TAMANHO_FONTE_MINIMO, cor, larguraDisponivel, x, y);
	}

	private String[] quebrarEmDuasLinhas(String texto, FontMetrics metrics, int larguraDisponivel) {
		String[] melhor = null;
		int menorLarguraMaxima = Integer.MAX_VALUE;
		for (int i = texto.indexOf(' '); i > 0; i = texto.indexOf(' ', i + 1)) {
			String primeira = texto.substring(0, i).trim();
			String segunda = texto.substring(i + 1).trim();
			int larguraMaxima = Math.max(metrics.stringWidth(primeira), metrics.stringWidth(segunda));
			if (larguraMaxima <= larguraDisponivel && larguraMaxima < menorLarguraMaxima) {
				menorLarguraMaxima = larguraMaxima;
				melhor = new String[] { primeira, segunda };
			}
		}
		return melhor;
	}

	private int desenharLinha(Graphics2D g, String texto, int estiloFonte, int tamanhoInicial, Color cor,
			int larguraDisponivel, int x, int y) {
		int tamanhoFonte = tamanhoInicial;
		Font fonte = new Font("SansSerif", estiloFonte, tamanhoFonte);
		FontMetrics metrics = g.getFontMetrics(fonte);
		String textoExibido = texto;

		while (metrics.stringWidth(textoExibido) > larguraDisponivel && tamanhoFonte > TAMANHO_FONTE_MINIMO) {
			tamanhoFonte--;
			fonte = new Font("SansSerif", estiloFonte, tamanhoFonte);
			metrics = g.getFontMetrics(fonte);
		}

		if (metrics.stringWidth(textoExibido) > larguraDisponivel) {
			while (metrics.stringWidth(textoExibido + "...") > larguraDisponivel && textoExibido.length() > 1) {
				textoExibido = textoExibido.substring(0, textoExibido.length() - 1);
			}
			textoExibido = textoExibido + "...";
		}

		g.setFont(fonte);
		g.setColor(cor);
		int linhaBase = y + metrics.getAscent();
		g.drawString(textoExibido, x, linhaBase);
		return linhaBase + metrics.getDescent() + (ESCALA_IMAGEM / 2);
	}

	public record InformacaoAssinatura(String nomeSignatario, String dataAssinatura, String emissor, String razao,
			boolean valido) {
	}

	public List<InformacaoAssinatura> verificarAssinaturas(byte[] conteudo) {
		validarConteudo(conteudo);

		try (PDDocument documento = Loader.loadPDF(conteudo)) {
			List<PDSignature> assinaturas = documento.getSignatureDictionaries();
			if (assinaturas == null || assinaturas.isEmpty()) {
				return List.of();
			}

			// Em um PDF com várias assinaturas, cada uma cobre o documento como ele
			// estava quando foi assinada (gravação incremental): apenas a última cobre
			// o arquivo inteiro. Se nem ela cobrir, algo foi acrescentado depois.
			long coberturaMaxima = 0;
			for (PDSignature assinatura : assinaturas) {
				coberturaMaxima = Math.max(coberturaMaxima, coberturaDe(assinatura));
			}
			boolean semAlteracaoPosterior = coberturaMaxima == conteudo.length;
			if (!semAlteracaoPosterior) {
				log.warn("O arquivo possui conteúdo acrescentado após a última assinatura.");
			}

			SimpleDateFormat formato = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss");
			List<InformacaoAssinatura> resultados = new ArrayList<>();

			for (PDSignature assinatura : assinaturas) {
				Calendar data = assinatura.getSignDate();
				String dataFormatada = data != null ? formato.format(data.getTime()) : "Data não informada";
				String nome = StringUtils.hasText(assinatura.getName()) ? assinatura.getName()
						: "Assinante Desconhecido";

				ResultadoVerificacao verificacao = verificarCms(conteudo, assinatura);

				resultados.add(new InformacaoAssinatura(nome, dataFormatada, verificacao.emissor(),
						assinatura.getReason(), verificacao.valida() && semAlteracaoPosterior));
			}

			return resultados;
		} catch (IOException e) {
			log.error("Erro ao ler o PDF para verificação de assinaturas", e);
			throw new PdfInvalidoException("Não foi possível processar o PDF. O arquivo pode estar corrompido.", e);
		}
	}

	/** Quantos bytes do arquivo a assinatura cobre, segundo o seu ByteRange. */
	private long coberturaDe(PDSignature assinatura) {
		int[] byteRange = assinatura.getByteRange();
		if (byteRange == null || byteRange.length != 4) {
			return 0;
		}
		return (long) byteRange[2] + byteRange[3];
	}

	/**
	 * Confere a assinatura CMS/PKCS#7: recalcula o resumo criptográfico sobre
	 * exatamente os bytes cobertos pela assinatura e o valida contra o
	 * certificado embutido no documento.
	 *
	 * <p>
	 * É o que permite verificar corretamente um documento com múltiplas
	 * assinaturas: cada uma é conferida sobre a sua própria faixa de bytes, e não
	 * sobre o arquivo final.
	 * </p>
	 */
	private ResultadoVerificacao verificarCms(byte[] conteudo, PDSignature assinatura) {
		try {
			byte[] conteudoAssinado = assinatura.getSignedContent(conteudo);
			byte[] blocoAssinatura = assinatura.getContents(conteudo);
			if (conteudoAssinado == null || blocoAssinatura == null || blocoAssinatura.length == 0) {
				return new ResultadoVerificacao(false, EMISSOR_DESCONHECIDO);
			}

			// O PDF reserva espaço fixo para a assinatura e completa o que sobra com
			// zeros: por isso lemos apenas a primeira estrutura ASN.1 do bloco, em vez
			// de entregar o vetor inteiro (com o preenchimento) ao Bouncy Castle.
			ContentInfo estrutura;
			try (ASN1InputStream leitor = new ASN1InputStream(blocoAssinatura)) {
				estrutura = ContentInfo.getInstance(leitor.readObject());
			}

			CMSSignedData dadosAssinados = new CMSSignedData(new CMSProcessableByteArray(conteudoAssinado),
					estrutura);

			SignerInformation signatario = dadosAssinados.getSignerInfos().getSigners().stream()
					.findFirst().orElse(null);
			if (signatario == null) {
				return new ResultadoVerificacao(false, EMISSOR_DESCONHECIDO);
			}

			Collection<?> certificadosDoSignatario = dadosAssinados.getCertificates()
					.getMatches(signatario.getSID());
			X509CertificateHolder certificado = certificadosDoSignatario.stream()
					.filter(X509CertificateHolder.class::isInstance)
					.map(X509CertificateHolder.class::cast)
					.findFirst().orElse(null);
			if (certificado == null) {
				return new ResultadoVerificacao(false, EMISSOR_DESCONHECIDO);
			}

			X509Certificate x509 = new JcaX509CertificateConverter()
					.setProvider(BouncyCastleProvider.PROVIDER_NAME).getCertificate(certificado);
			String emissor = NomeCertificado.nomeComum(x509.getIssuerX500Principal());

			boolean valida = signatario.verify(new JcaSimpleSignerInfoVerifierBuilder()
					.setProvider(BouncyCastleProvider.PROVIDER_NAME).build(certificado));

			return new ResultadoVerificacao(valida, emissor);
		} catch (Exception e) {
			log.warn("Assinatura inválida, corrompida ou não verificável: {}", e.getMessage());
			return new ResultadoVerificacao(false, EMISSOR_DESCONHECIDO);
		}
	}

	private record ResultadoVerificacao(boolean valida, String emissor) {
	}
}
