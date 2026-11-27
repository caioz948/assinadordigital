package br.edu.utfpr.td.tsi.assinadordigital.security;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.BufferingClientHttpRequestFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import br.edu.utfpr.td.tsi.assinadordigital.config.LdapApiProperties;
import br.edu.utfpr.td.tsi.assinadordigital.dto.UsuarioDTO;
import br.edu.utfpr.td.tsi.assinadordigital.exception.ServicoUsuariosIndisponivelException;

/**
 * Cliente da Web API de Usuários da UTFPR.
 *
 * <p>
 * Além de autenticar (<code>POST /usuario/autenticar</code>), expõe a consulta
 * <code>GET /usuario</code> usada pelo autocompletar de signatários: por
 * <code>nome</code> (busca parcial, devolve uma lista) ou por
 * <code>username</code> (devolve um único usuário).
 * </p>
 *
 * <p>
 * Quando não há resultados, a API responde <code>401</code> em vez de uma lista
 * vazia - por isso qualquer <code>4xx</code> é tratado aqui como "nada
 * encontrado", e não como erro.
 * </p>
 */
@Component
public class LdapApiClient {

	private static final Logger log = LoggerFactory.getLogger(LdapApiClient.class);

	private final RestClient restClient;

	public LdapApiClient(LdapApiProperties properties) {
		SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
		requestFactory.setConnectTimeout(properties.getConnectTimeout());
		requestFactory.setReadTimeout(properties.getReadTimeout());

		this.restClient = RestClient.builder()
				.baseUrl(properties.getUrl())
				.requestFactory(new BufferingClientHttpRequestFactory(requestFactory))
				.build();
	}

	public Optional<UsuarioDTO> autenticar(String username, String senha) {
		try {
			UsuarioDTO usuario = restClient.post()
					.uri("/usuario/autenticar")
					.contentType(MediaType.APPLICATION_JSON)
					.accept(MediaType.APPLICATION_JSON)
					.body(new Credenciais(username, senha))
					.retrieve()
					.body(UsuarioDTO.class);

			if (usuario == null || !StringUtils.hasText(usuario.username())) {
				return Optional.empty();
			}
			return Optional.of(usuario);
		} catch (HttpClientErrorException ex) {
			log.info("LDAP-API recusou a autenticação de '{}': HTTP {}", username, ex.getStatusCode().value());
			return Optional.empty();
		} catch (RestClientException ex) {
			log.error("Falha ao comunicar com a LDAP-API: {}", ex.getMessage());
			throw new AuthenticationServiceException("Serviço de autenticação indisponível.", ex);
		}
	}

	/** Busca usuários cujo nome contenha o texto informado. */
	public List<UsuarioDTO> buscarPorNome(String nome) {
		if (!StringUtils.hasText(nome)) {
			return List.of();
		}
		try {
			UsuarioDTO[] usuarios = restClient.get()
					.uri(uriBuilder -> uriBuilder.path("/usuario").queryParam("nome", nome.trim()).build())
					.accept(MediaType.APPLICATION_JSON)
					.retrieve()
					.body(UsuarioDTO[].class);

			if (usuarios == null) {
				return List.of();
			}
			return Arrays.stream(usuarios).filter(usuario -> StringUtils.hasText(usuario.username())).toList();
		} catch (HttpClientErrorException ex) {
			log.debug("Busca por nome '{}' sem resultados na LDAP-API: HTTP {}", nome, ex.getStatusCode().value());
			return List.of();
		} catch (RestClientException ex) {
			log.error("Falha ao consultar usuários na LDAP-API: {}", ex.getMessage());
			throw new ServicoUsuariosIndisponivelException(
					"Não foi possível consultar os usuários da UTFPR. Tente novamente mais tarde.", ex);
		}
	}

	/** Busca um usuário pelo username institucional. */
	public Optional<UsuarioDTO> buscarPorUsername(String username) {
		if (!StringUtils.hasText(username)) {
			return Optional.empty();
		}
		try {
			UsuarioDTO usuario = restClient.get()
					.uri(uriBuilder -> uriBuilder.path("/usuario").queryParam("username", username.trim()).build())
					.accept(MediaType.APPLICATION_JSON)
					.retrieve()
					.body(UsuarioDTO.class);

			if (usuario == null || !StringUtils.hasText(usuario.username())) {
				return Optional.empty();
			}
			return Optional.of(usuario);
		} catch (HttpClientErrorException ex) {
			log.debug("Usuário '{}' não encontrado na LDAP-API: HTTP {}", username, ex.getStatusCode().value());
			return Optional.empty();
		} catch (RestClientException ex) {
			log.error("Falha ao consultar usuários na LDAP-API: {}", ex.getMessage());
			throw new ServicoUsuariosIndisponivelException(
					"Não foi possível consultar os usuários da UTFPR. Tente novamente mais tarde.", ex);
		}
	}

	private record Credenciais(String username, String senha) {
	}
}
