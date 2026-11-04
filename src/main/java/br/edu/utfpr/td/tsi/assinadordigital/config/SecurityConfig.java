package br.edu.utfpr.td.tsi.assinadordigital.config;

import java.io.IOException;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import br.edu.utfpr.td.tsi.assinadordigital.dto.ErroResponse;
import br.edu.utfpr.td.tsi.assinadordigital.security.EmailDeAlunoException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

@Configuration
public class SecurityConfig {

	private static final String PAGINA_LOGIN = "/login.html";

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, JsonMapper jsonMapper) throws Exception {
		http
				.authorizeHttpRequests(autorizacao -> autorizacao
						.requestMatchers(PAGINA_LOGIN, "/css/**", "/img/**", "/js/login.js", "/favicon.ico", "/error").permitAll()
						.anyRequest().authenticated())
				.formLogin(login -> login
						.loginPage(PAGINA_LOGIN)
						.loginProcessingUrl("/login")
						.successHandler((request, response, authentication) -> escreverJson(jsonMapper, response,
								HttpStatus.OK, new LoginResponse(true, "Login realizado com sucesso.", "/")))
						.failureHandler((request, response, ex) -> {
							boolean servicoIndisponivel = ex instanceof AuthenticationServiceException;
							String mensagem = servicoIndisponivel
									? "Não foi possível conectar ao serviço de autenticação da UTFPR. Tente novamente mais tarde."
									: ex instanceof EmailDeAlunoException ? ex.getMessage() : "Usuário ou senha inválidos.";
							HttpStatus status = servicoIndisponivel ? HttpStatus.SERVICE_UNAVAILABLE
									: HttpStatus.UNAUTHORIZED;
							escreverJson(jsonMapper, response, status, ErroResponse.of(mensagem));
						})
						.permitAll())
				.logout(logout -> logout
						.logoutUrl("/logout")
						.logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
				.exceptionHandling(excecoes -> excecoes
						.defaultAuthenticationEntryPointFor(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
								PathPatternRequestMatcher.withDefaults().matcher("/api/**")))
				.csrf(csrf -> csrf.spa())
				.addFilterAfter(new CsrfCookieFilter(), BasicAuthenticationFilter.class);

		return http.build();
	}

	private static void escreverJson(JsonMapper jsonMapper, HttpServletResponse response, HttpStatus status,
			Object corpo) throws IOException {
		response.setStatus(status.value());
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.setCharacterEncoding("UTF-8");
		jsonMapper.writeValue(response.getWriter(), corpo);
	}

	record LoginResponse(boolean sucesso, String mensagem, String redirecionar) {
	}

	private static final class CsrfCookieFilter extends OncePerRequestFilter {

		@Override
		protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
				FilterChain filterChain) throws ServletException, IOException {
			CsrfToken csrfToken = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
			if (csrfToken != null) {
				csrfToken.getToken();
			}
			filterChain.doFilter(request, response);
		}
	}
}
