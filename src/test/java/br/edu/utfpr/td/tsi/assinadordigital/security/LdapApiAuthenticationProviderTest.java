package br.edu.utfpr.td.tsi.assinadordigital.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

import br.edu.utfpr.td.tsi.assinadordigital.dto.UsuarioDTO;

class LdapApiAuthenticationProviderTest {

	private static final UsuarioDTO IVAN = new UsuarioDTO("ivanlsalvadori", "Ivan Luiz Salvadori",
			"ivanlsalvadori@utfpr.edu.br", null, "Professor Do Magisterio Superior", "COTSI-TD", "229407", "Toledo");

	private LdapApiClient ldapApiClient;
	private LdapApiAuthenticationProvider provider;

	@BeforeEach
	void setUp() {
		ldapApiClient = mock(LdapApiClient.class);
		provider = new LdapApiAuthenticationProvider(ldapApiClient);
	}

	@Test
	void autenticaUsuarioValidoComPrincipalDaLdapApi() {
		when(ldapApiClient.autenticar("ivanlsalvadori", "minhaSenha")).thenReturn(Optional.of(IVAN));

		Authentication resultado = provider
				.authenticate(UsernamePasswordAuthenticationToken.unauthenticated("ivanlsalvadori", "minhaSenha"));

		assertThat(resultado.isAuthenticated()).isTrue();
		assertThat(resultado.getPrincipal()).isEqualTo(IVAN);
		assertThat(resultado.getName()).isEqualTo("ivanlsalvadori");
		assertThat(resultado.getCredentials()).isNull();
		assertThat(resultado.getAuthorities()).extracting(GrantedAuthority::getAuthority)
				.containsExactly(LdapApiAuthenticationProvider.ROLE_USUARIO);
	}

	@Test
	void aceitaEmailInstitucionalEnviandoApenasUsername() {
		when(ldapApiClient.autenticar("ivanlsalvadori", "minhaSenha")).thenReturn(Optional.of(IVAN));

		Authentication resultado = provider.authenticate(
				UsernamePasswordAuthenticationToken.unauthenticated(" IvanLSalvadori@utfpr.edu.br ", "minhaSenha"));

		assertThat(resultado.getPrincipal()).isEqualTo(IVAN);
	}

	@Test
	void normalizaEmailUsernameERaDoAluno() {
		assertThat(LdapApiAuthenticationProvider.normalizarUsername("ivanlsalvadori@utfpr.edu.br"))
				.isEqualTo("ivanlsalvadori");
		assertThat(LdapApiAuthenticationProvider.normalizarUsername("ivanlsalvadori")).isEqualTo("ivanlsalvadori");
		assertThat(LdapApiAuthenticationProvider.normalizarUsername("A1234567")).isEqualTo("a1234567");
		assertThat(LdapApiAuthenticationProvider.normalizarUsername(" 1234567 ")).isEqualTo("a1234567");
	}

	@Test
	void recusaCredenciaisNaoAceitasPelaLdapApi() {
		when(ldapApiClient.autenticar("naoexiste", "x")).thenReturn(Optional.empty());

		assertThatThrownBy(
				() -> provider.authenticate(UsernamePasswordAuthenticationToken.unauthenticated("naoexiste", "x")))
				.isInstanceOf(BadCredentialsException.class);
	}

	@Test
	void orientaAlunoQueUsaEmailEmVezDoRa() {
		when(ldapApiClient.autenticar("sabrina.2023", "x")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> provider.authenticate(
				UsernamePasswordAuthenticationToken.unauthenticated("Sabrina.2023@alunos.utfpr.edu.br", "x")))
				.isInstanceOf(EmailDeAlunoException.class)
				.hasMessageContaining("RA");
	}

	@Test
	void recusaSenhaVaziaSemChamarLdapApi() {
		assertThatThrownBy(
				() -> provider.authenticate(UsernamePasswordAuthenticationToken.unauthenticated("ivanlsalvadori", "")))
				.isInstanceOf(BadCredentialsException.class);

		verify(ldapApiClient, never()).autenticar(anyString(), anyString());
	}

	@Test
	void propagaIndisponibilidadeDaLdapApi() {
		when(ldapApiClient.autenticar("ivanlsalvadori", "x"))
				.thenThrow(new AuthenticationServiceException("indisponível"));

		assertThatThrownBy(() -> provider
				.authenticate(UsernamePasswordAuthenticationToken.unauthenticated("ivanlsalvadori", "x")))
				.isInstanceOf(AuthenticationServiceException.class);
	}
}
