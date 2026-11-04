package br.edu.utfpr.td.tsi.assinadordigital.security;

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

	private record Credenciais(String username, String senha) {
	}
}
