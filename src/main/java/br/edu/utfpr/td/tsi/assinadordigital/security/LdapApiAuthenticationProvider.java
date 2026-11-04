package br.edu.utfpr.td.tsi.assinadordigital.security;

import java.util.List;
import java.util.Locale;

import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import br.edu.utfpr.td.tsi.assinadordigital.dto.UsuarioDTO;

@Component
public class LdapApiAuthenticationProvider implements AuthenticationProvider {

	static final String ROLE_USUARIO = "ROLE_USUARIO";
	private static final String DOMINIO_EMAIL_ALUNO = "@alunos.utfpr.edu.br";

	private final LdapApiClient ldapApiClient;

	public LdapApiAuthenticationProvider(LdapApiClient ldapApiClient) {
		this.ldapApiClient = ldapApiClient;
	}

	@Override
	public Authentication authenticate(Authentication authentication) {
		String username = normalizarUsername(authentication.getName());
		String senha = authentication.getCredentials() != null ? authentication.getCredentials().toString() : "";

		if (!StringUtils.hasText(username) || !StringUtils.hasText(senha)) {
			throw new BadCredentialsException("Informe usuário e senha.");
		}

		UsuarioDTO usuario = ldapApiClient.autenticar(username, senha)
				.orElseThrow(() -> ehEmailDeAluno(authentication.getName()) ? new EmailDeAlunoException()
						: new BadCredentialsException("Usuário ou senha inválidos."));

		return UsernamePasswordAuthenticationToken.authenticated(usuario, null,
				List.of(new SimpleGrantedAuthority(ROLE_USUARIO)));
	}

	@Override
	public boolean supports(Class<?> authentication) {
		return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
	}

	static boolean ehEmailDeAluno(String informado) {
		return informado != null && informado.trim().toLowerCase(Locale.ROOT).endsWith(DOMINIO_EMAIL_ALUNO);
	}

	static String normalizarUsername(String informado) {
		if (informado == null) {
			return "";
		}
		String username = informado.trim().toLowerCase(Locale.ROOT);
		int arroba = username.indexOf('@');
		if (arroba >= 0) {
			username = username.substring(0, arroba);
		}
		if (!username.isEmpty() && username.chars().allMatch(Character::isDigit)) {
			username = "a" + username;
		}
		return username;
	}
}
