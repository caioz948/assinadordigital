package br.edu.utfpr.td.tsi.assinadordigital.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Configuração das notificações enviadas aos usuários convidados a assinar.
 *
 * <p>
 * Com {@code email-habilitado=false} (padrão) nenhuma mensagem é enviada de
 * fato: o conteúdo do e-mail é apenas registrado no log, o que permite rodar e
 * demonstrar o sistema sem um servidor SMTP configurado.
 * </p>
 */
@Component
@ConfigurationProperties(prefix = "assinatura.notificacao")
public class NotificacaoProperties {

	/** Liga o envio real de e-mails (exige {@code spring.mail.*} configurado). */
	private boolean emailHabilitado = false;

	/** Remetente das mensagens. */
	private String remetente = "assinador-digital@utfpr.edu.br";

	/** Endereço base da aplicação, usado nos links das mensagens. */
	private String urlBase = "http://localhost:8080";

	public boolean isEmailHabilitado() {
		return emailHabilitado;
	}

	public void setEmailHabilitado(boolean emailHabilitado) {
		this.emailHabilitado = emailHabilitado;
	}

	public String getRemetente() {
		return remetente;
	}

	public void setRemetente(String remetente) {
		this.remetente = remetente;
	}

	public String getUrlBase() {
		return urlBase;
	}

	public void setUrlBase(String urlBase) {
		this.urlBase = urlBase;
	}
}
