package br.edu.utfpr.td.tsi.assinadordigital.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.jayway.jsonpath.JsonPath;

import br.edu.utfpr.td.tsi.assinadordigital.dto.UsuarioDTO;
import br.edu.utfpr.td.tsi.assinadordigital.security.LdapApiClient;

/**
 * Fluxo de múltiplas assinaturas (Sprint #4): convite, painel de pendências,
 * coleta das assinaturas sobre o mesmo documento guardado no servidor e
 * autocompletar de usuários.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SolicitacaoAssinaturaFluxoTest {

	private static final UsuarioDTO IVAN = new UsuarioDTO("ivanlsalvadori", "Ivan Luiz Salvadori",
			"ivanlsalvadori@utfpr.edu.br", null, "Professor Do Magisterio Superior", "COTSI-TD", "229407", "Toledo");
	private static final UsuarioDTO FABIO = new UsuarioDTO("fabioe", "Fabio Engel de Camargo",
			"fabioe@utfpr.edu.br", null, "Professor Do Magisterio Superior", "COTSI-TD", "123456", "Toledo");
	private static final UsuarioDTO ESTRANHO = new UsuarioDTO("outrapessoa", "Outra Pessoa",
			"outrapessoa@utfpr.edu.br", null, "Servidor", "DIRGE-TD", "999999", "Toledo");

	private static final String SIGNATARIOS_JSON = """
			{
			  "titulo": "Ata da reunião de 03/11/2026",
			  "mensagem": "Por favor, assinem até sexta-feira.",
			  "signatarios": [
			    { "username": "ivanlsalvadori", "nome": "Ivan Luiz Salvadori", "email": "ivanlsalvadori@utfpr.edu.br" },
			    { "username": "fabioe", "nome": "Fabio Engel de Camargo", "email": "fabioe@utfpr.edu.br" }
			  ]
			}""";

	@TempDir
	static Path armazenamento;

	@DynamicPropertySource
	static void configurarArmazenamento(DynamicPropertyRegistry registro) {
		registro.add("assinatura.armazenamento.diretorio", () -> armazenamento.toString());
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private PdfService pdfService;

	@MockitoBean
	private LdapApiClient ldapApiClient;

	// ------------------------------------------------------------------
	// Criação e armazenamento temporário
	// ------------------------------------------------------------------

	@Test
	void criaSolicitacaoEGuardaODocumentoNoServidor() throws Exception {
		String id = criarSolicitacao();

		Path pasta = armazenamento.resolve(id);
		assertThat(pasta.resolve("documento.pdf")).exists();
		assertThat(pasta.resolve("solicitacao.json")).exists();
		assertThat(Files.readString(pasta.resolve("solicitacao.json"))).contains("ivanlsalvadori", "fabioe");
	}

	@Test
	void recusaSolicitacaoSemSignatarios() throws Exception {
		mockMvc.perform(multipart("/api/v1/solicitacoes")
				.file(arquivoPdf())
				.param("signatarios", "{\"signatarios\": []}")
				.with(como(IVAN)).with(csrf()))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.mensagem").value("Informe ao menos um signatário para o documento."));
	}

	// ------------------------------------------------------------------
	// Painel de notificações
	// ------------------------------------------------------------------

	@Test
	void painelDeNotificacoesMostraApenasOsDocumentosDoProprioUsuario() throws Exception {
		criarSolicitacao();

		mockMvc.perform(get("/api/v1/solicitacoes/pendentes").with(como(FABIO)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].titulo").value("Ata da reunião de 03/11/2026"))
				.andExpect(jsonPath("$[0].aguardaMinhaAssinatura").value(true))
				.andExpect(jsonPath("$[0].totalSignatarios").value(2));

		mockMvc.perform(get("/api/v1/solicitacoes/pendentes").with(como(ESTRANHO)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
	}

	// ------------------------------------------------------------------
	// Coleta das assinaturas
	// ------------------------------------------------------------------

	@Test
	void coletaAsAssinaturasNoMesmoDocumentoAteConcluir() throws Exception {
		String id = criarSolicitacao();

		mockMvc.perform(post("/api/v1/solicitacoes/{id}/assinar", id).with(como(IVAN)).with(csrf()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PENDENTE"))
				.andExpect(jsonPath("$.totalAssinados").value(1));

		mockMvc.perform(post("/api/v1/solicitacoes/{id}/assinar", id)
				.param("pagina", "1").param("x", "60").param("y", "60").param("width", "180").param("height", "70")
				.with(como(FABIO)).with(csrf()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CONCLUIDA"))
				.andExpect(jsonPath("$.totalAssinados").value(2));

		byte[] assinado = mockMvc.perform(get("/api/v1/solicitacoes/{id}/download", id).with(como(IVAN)))
				.andExpect(status().isOk())
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsByteArray();

		List<PdfService.InformacaoAssinatura> assinaturas = pdfService.verificarAssinaturas(assinado);
		assertThat(assinaturas).hasSize(2);
		assertThat(assinaturas).allMatch(PdfService.InformacaoAssinatura::valido);
		assertThat(assinaturas).extracting(PdfService.InformacaoAssinatura::nomeSignatario)
				.containsExactlyInAnyOrder("Ivan Luiz Salvadori", "Fabio Engel de Camargo");
	}

	@Test
	void acusaDocumentoAlteradoDepoisDeAssinado() throws Exception {
		String id = criarSolicitacao();

		mockMvc.perform(post("/api/v1/solicitacoes/{id}/assinar", id).with(como(IVAN)).with(csrf()))
				.andExpect(status().isOk());
		mockMvc.perform(post("/api/v1/solicitacoes/{id}/assinar", id).with(como(FABIO)).with(csrf()))
				.andExpect(status().isOk());

		byte[] assinado = mockMvc.perform(get("/api/v1/solicitacoes/{id}/download", id).with(como(IVAN)))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsByteArray();

		// Simula alguém salvando conteúdo no arquivo depois das assinaturas.
		byte[] acrescimo = "\n% alterado\n".getBytes(StandardCharsets.US_ASCII);
		byte[] adulterado = Arrays.copyOf(assinado, assinado.length + acrescimo.length);
		System.arraycopy(acrescimo, 0, adulterado, assinado.length, acrescimo.length);

		assertThat(pdfService.verificarAssinaturas(adulterado))
				.isNotEmpty()
				.noneMatch(PdfService.InformacaoAssinatura::valido);
	}

	@Test
	void naoPermiteQueOMesmoUsuarioAssineDuasVezes() throws Exception {
		String id = criarSolicitacao();

		mockMvc.perform(post("/api/v1/solicitacoes/{id}/assinar", id).with(como(IVAN)).with(csrf()))
				.andExpect(status().isOk());

		mockMvc.perform(post("/api/v1/solicitacoes/{id}/assinar", id).with(como(IVAN)).with(csrf()))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.mensagem").value("Você já assinou este documento."));
	}

	@Test
	void naoDisponibilizaODocumentoFinalAntesDeTodosAssinarem() throws Exception {
		String id = criarSolicitacao();

		mockMvc.perform(get("/api/v1/solicitacoes/{id}/download", id).with(como(IVAN)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.mensagem").value("O documento ainda não recebeu todas as assinaturas."));
	}

	// ------------------------------------------------------------------
	// Controle de acesso
	// ------------------------------------------------------------------

	@Test
	void quemNaoFoiConvidadoNaoAcessaNemAssinaODocumento() throws Exception {
		String id = criarSolicitacao();

		mockMvc.perform(get("/api/v1/solicitacoes/{id}", id).with(como(ESTRANHO)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/v1/solicitacoes/{id}/arquivo", id).with(como(ESTRANHO)))
				.andExpect(status().isForbidden());

		mockMvc.perform(post("/api/v1/solicitacoes/{id}/assinar", id).with(como(ESTRANHO)).with(csrf()))
				.andExpect(status().isForbidden());
	}

	@Test
	void apenasOSolicitanteCancelaEOCancelamentoApagaODocumento() throws Exception {
		String id = criarSolicitacao();

		mockMvc.perform(delete("/api/v1/solicitacoes/{id}", id).with(como(FABIO)).with(csrf()))
				.andExpect(status().isForbidden());

		mockMvc.perform(delete("/api/v1/solicitacoes/{id}", id).with(como(IVAN)).with(csrf()))
				.andExpect(status().isNoContent());

		assertThat(armazenamento.resolve(id)).doesNotExist();

		mockMvc.perform(get("/api/v1/solicitacoes/{id}", id).with(como(IVAN)))
				.andExpect(status().isNotFound());
	}

	@Test
	void disponibilizaOArquivoGuardadoParaPreviaDeQuemVaiAssinar() throws Exception {
		String id = criarSolicitacao();

		byte[] conteudo = mockMvc.perform(get("/api/v1/solicitacoes/{id}/arquivo", id).with(como(FABIO)))
				.andExpect(status().isOk())
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsByteArray();

		assertThat(new String(conteudo, 0, 5)).isEqualTo("%PDF-");
	}

	// ------------------------------------------------------------------
	// Autocompletar de usuários
	// ------------------------------------------------------------------

	@Test
	void autocompletarBuscaUsuariosPeloNomeNaWebApiDaUtfpr() throws Exception {
		when(ldapApiClient.buscarPorNome("fabio")).thenReturn(List.of(FABIO));

		mockMvc.perform(get("/api/v1/usuarios/buscar").param("nome", "fabio").with(como(IVAN)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].username").value("fabioe"))
				.andExpect(jsonPath("$[0].nome").value("Fabio Engel de Camargo"))
				.andExpect(jsonPath("$[0].email").value("fabioe@utfpr.edu.br"));
	}

	@Test
	void autocompletarIgnoraTermosMuitoCurtos() throws Exception {
		mockMvc.perform(get("/api/v1/usuarios/buscar").param("nome", "fa").with(como(IVAN)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));

		org.mockito.Mockito.verify(ldapApiClient, org.mockito.Mockito.never()).buscarPorNome(anyString());
	}

	// ------------------------------------------------------------------
	// Apoio
	// ------------------------------------------------------------------

	private String criarSolicitacao() throws Exception {
		String corpo = mockMvc.perform(multipart("/api/v1/solicitacoes")
				.file(arquivoPdf())
				.param("signatarios", SIGNATARIOS_JSON)
				.with(como(IVAN)).with(csrf()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PENDENTE"))
				.andExpect(jsonPath("$.totalSignatarios").value(2))
				.andExpect(jsonPath("$.totalAssinados").value(0))
				.andReturn().getResponse().getContentAsString();

		return JsonPath.read(corpo, "$.id");
	}

	private static MockMultipartFile arquivoPdf() throws IOException {
		return new MockMultipartFile("arquivo", "ata.pdf", MediaType.APPLICATION_PDF_VALUE, pdfDeUmaPagina());
	}

	private static byte[] pdfDeUmaPagina() throws IOException {
		try (PDDocument documento = new PDDocument()) {
			documento.addPage(new PDPage(PDRectangle.A4));
			ByteArrayOutputStream saida = new ByteArrayOutputStream();
			documento.save(saida);
			return saida.toByteArray();
		}
	}

	private static RequestPostProcessor como(UsuarioDTO usuario) {
		return authentication(UsernamePasswordAuthenticationToken.authenticated(usuario, null,
				Stream.of(new SimpleGrantedAuthority("ROLE_USUARIO")).toList()));
	}
}
