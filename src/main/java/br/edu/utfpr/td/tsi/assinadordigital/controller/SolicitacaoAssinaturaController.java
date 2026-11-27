package br.edu.utfpr.td.tsi.assinadordigital.controller;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import br.edu.utfpr.td.tsi.assinadordigital.dto.NovaSolicitacaoRequest;
import br.edu.utfpr.td.tsi.assinadordigital.dto.SolicitacaoAssinaturaDTO;
import br.edu.utfpr.td.tsi.assinadordigital.dto.UsuarioDTO;
import br.edu.utfpr.td.tsi.assinadordigital.exception.SolicitacaoInvalidaException;
import br.edu.utfpr.td.tsi.assinadordigital.service.PosicaoAssinaturaRequest;
import br.edu.utfpr.td.tsi.assinadordigital.service.ResultadoAssinatura;
import br.edu.utfpr.td.tsi.assinadordigital.service.SolicitacaoAssinaturaService;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Solicitações de assinatura com múltiplos signatários.
 *
 * <pre>
 * POST   /api/v1/solicitacoes                 cria a solicitação (PDF + signatários)
 * GET    /api/v1/solicitacoes/pendentes       painel de notificações do usuário logado
 * GET    /api/v1/solicitacoes/minhas          solicitações criadas pelo usuário logado
 * GET    /api/v1/solicitacoes/{id}            detalhes de uma solicitação
 * GET    /api/v1/solicitacoes/{id}/arquivo    PDF guardado (prévia antes de assinar)
 * POST   /api/v1/solicitacoes/{id}/assinar    registra a assinatura do usuário logado
 * GET    /api/v1/solicitacoes/{id}/download   PDF final, após todas as assinaturas
 * DELETE /api/v1/solicitacoes/{id}            cancela (pendente) ou descarta (concluída)
 * </pre>
 */
@RestController
@RequestMapping("/api/v1/solicitacoes")
public class SolicitacaoAssinaturaController {

	private final SolicitacaoAssinaturaService solicitacaoService;
	private final JsonMapper jsonMapper;

	public SolicitacaoAssinaturaController(SolicitacaoAssinaturaService solicitacaoService, JsonMapper jsonMapper) {
		this.solicitacaoService = solicitacaoService;
		this.jsonMapper = jsonMapper;
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<SolicitacaoAssinaturaDTO> criar(
			@AuthenticationPrincipal UsuarioDTO usuario,
			@RequestParam("arquivo") MultipartFile arquivo,
			@RequestParam("signatarios") String signatarios) {

		NovaSolicitacaoRequest requisicao = lerRequisicao(signatarios);
		return ResponseEntity.ok(solicitacaoService.criar(arquivo, requisicao, usuario));
	}

	@GetMapping("/pendentes")
	public ResponseEntity<List<SolicitacaoAssinaturaDTO>> pendentes(@AuthenticationPrincipal UsuarioDTO usuario) {
		return ResponseEntity.ok(solicitacaoService.listarPendentesDe(usuario));
	}

	@GetMapping("/minhas")
	public ResponseEntity<List<SolicitacaoAssinaturaDTO>> minhas(@AuthenticationPrincipal UsuarioDTO usuario) {
		return ResponseEntity.ok(solicitacaoService.listarCriadasPor(usuario));
	}

	@GetMapping("/{id}")
	public ResponseEntity<SolicitacaoAssinaturaDTO> detalhar(@AuthenticationPrincipal UsuarioDTO usuario,
			@PathVariable String id) {
		return ResponseEntity.ok(solicitacaoService.buscar(id, usuario));
	}

	@GetMapping("/{id}/arquivo")
	public ResponseEntity<byte[]> arquivo(@AuthenticationPrincipal UsuarioDTO usuario, @PathVariable String id) {
		byte[] conteudo = solicitacaoService.conteudoAtual(id, usuario);

		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.APPLICATION_PDF);
		headers.setContentDisposition(ContentDisposition.inline().filename("documento.pdf").build());
		headers.setCacheControl("no-store");

		return ResponseEntity.ok().headers(headers).body(conteudo);
	}

	@PostMapping("/{id}/assinar")
	public ResponseEntity<SolicitacaoAssinaturaDTO> assinar(
			@AuthenticationPrincipal UsuarioDTO usuario,
			@PathVariable String id,
			@RequestParam(value = "pagina", required = false) Integer pagina,
			@RequestParam(value = "x", required = false) Float x,
			@RequestParam(value = "y", required = false) Float y,
			@RequestParam(value = "width", required = false) Float width,
			@RequestParam(value = "height", required = false) Float height) {

		PosicaoAssinaturaRequest posicao = new PosicaoAssinaturaRequest(pagina, x, y, width, height);
		return ResponseEntity.ok(solicitacaoService.assinar(id, usuario, posicao));
	}

	@GetMapping("/{id}/download")
	public ResponseEntity<byte[]> download(@AuthenticationPrincipal UsuarioDTO usuario, @PathVariable String id) {
		ResultadoAssinatura resultado = solicitacaoService.baixarDocumentoFinal(id, usuario);

		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.APPLICATION_PDF);
		headers.setContentDisposition(
				ContentDisposition.attachment().filename(resultado.nomeArquivo(), StandardCharsets.UTF_8).build());

		return ResponseEntity.ok().headers(headers).body(resultado.conteudo());
	}

	@DeleteMapping("/{id}")
	public ResponseEntity<Void> remover(@AuthenticationPrincipal UsuarioDTO usuario, @PathVariable String id,
			@RequestParam(value = "concluida", defaultValue = "false") boolean concluida) {
		if (concluida) {
			solicitacaoService.descartar(id, usuario);
		} else {
			solicitacaoService.cancelar(id, usuario);
		}
		return ResponseEntity.noContent().build();
	}

	private NovaSolicitacaoRequest lerRequisicao(String json) {
		try {
			return jsonMapper.readValue(json, NovaSolicitacaoRequest.class);
		} catch (JacksonException e) {
			throw new SolicitacaoInvalidaException("Não foi possível interpretar a lista de signatários enviada.");
		}
	}
}
