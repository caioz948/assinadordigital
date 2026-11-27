package br.edu.utfpr.td.tsi.assinadordigital.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import br.edu.utfpr.td.tsi.assinadordigital.config.NotificacaoProperties;
import br.edu.utfpr.td.tsi.assinadordigital.model.Signatario;
import br.edu.utfpr.td.tsi.assinadordigital.model.SolicitacaoAssinatura;

/**
 * Notificações por e-mail sobre solicitações de assinatura.
 *
 * <p>
 * Com {@code assinatura.notificacao.email-habilitado=false} (padrão) ou sem um
 * {@code JavaMailSender} configurado, as mensagens são apenas registradas no
 * log com o prefixo {@code [E-MAIL SIMULADO]}. Assim o sistema pode ser
 * executado e demonstrado sem depender de um servidor SMTP, e basta ligar a
 * propriedade (com {@code spring.mail.*} preenchido) para que os e-mails
 * passem a ser enviados de verdade.
 * </p>
 *
 * <p>
 * O envio é assíncrono: uma caixa de e-mail lenta ou fora do ar não deve
 * atrasar nem derrubar a criação da solicitação ou a assinatura.
 * </p>
 */
@Service
public class NotificacaoEmailService {

	private static final Logger log = LoggerFactory.getLogger(NotificacaoEmailService.class);

	private final NotificacaoProperties propriedades;
	private final ObjectProvider<JavaMailSender> mailSender;

	public NotificacaoEmailService(NotificacaoProperties propriedades, ObjectProvider<JavaMailSender> mailSender) {
		this.propriedades = propriedades;
		this.mailSender = mailSender;
	}

	/** Avisa um usuário de que ele foi convidado a assinar um documento. */
	@Async
	public void notificarConvite(SolicitacaoAssinatura solicitacao, Signatario signatario) {
		String assunto = "[Assinador Digital UTFPR] Documento aguardando sua assinatura";
		String corpo = """
				Olá, %s!

				%s solicitou a sua assinatura no documento "%s".%s

				Acesse o Assinador Digital para assinar:
				%s

				O documento ficará guardado no servidor até que todos os %d signatário(s) assinem.

				--
				Assinador Digital UTFPR (mensagem automática, não responda)"""
				.formatted(
						primeiroNome(signatario.getNome()),
						solicitacao.getSolicitanteNome(),
						tituloExibido(solicitacao),
						recado(solicitacao),
						propriedades.getUrlBase(),
						solicitacao.getSignatarios().size());

		enviar(signatario.getEmail(), assunto, corpo);
	}

	/** Avisa o solicitante de que mais um signatário assinou. */
	@Async
	public void notificarAssinaturaRegistrada(SolicitacaoAssinatura solicitacao, Signatario signatario) {
		String assunto = "[Assinador Digital UTFPR] %s assinou \"%s\""
				.formatted(signatario.getNome(), tituloExibido(solicitacao));
		String corpo = """
				Olá, %s!

				%s acabou de assinar o documento "%s".

				Progresso: %d de %d assinatura(s).

				Acompanhe em: %s

				--
				Assinador Digital UTFPR (mensagem automática, não responda)"""
				.formatted(
						primeiroNome(solicitacao.getSolicitanteNome()),
						signatario.getNome(),
						tituloExibido(solicitacao),
						solicitacao.totalAssinados(),
						solicitacao.getSignatarios().size(),
						propriedades.getUrlBase());

		enviar(solicitacao.getSolicitanteEmail(), assunto, corpo);
	}

	/** Avisa solicitante e signatários de que o documento foi concluído. */
	@Async
	public void notificarConclusao(SolicitacaoAssinatura solicitacao) {
		String assunto = "[Assinador Digital UTFPR] Documento \"%s\" totalmente assinado"
				.formatted(tituloExibido(solicitacao));
		String corpo = """
				Olá!

				O documento "%s" recebeu todas as %d assinatura(s) solicitada(s) e já pode ser baixado.

				Acesse o Assinador Digital: %s

				--
				Assinador Digital UTFPR (mensagem automática, não responda)"""
				.formatted(
						tituloExibido(solicitacao),
						solicitacao.getSignatarios().size(),
						propriedades.getUrlBase());

		enviar(solicitacao.getSolicitanteEmail(), assunto, corpo);
		solicitacao.getSignatarios().forEach(signatario -> enviar(signatario.getEmail(), assunto, corpo));
	}

	/** Avisa os signatários pendentes de que a solicitação foi cancelada. */
	@Async
	public void notificarCancelamento(SolicitacaoAssinatura solicitacao) {
		String assunto = "[Assinador Digital UTFPR] Solicitação de assinatura cancelada";
		String corpo = """
				Olá!

				%s cancelou a solicitação de assinatura do documento "%s".
				Nenhuma ação é mais necessária e o documento foi removido do servidor.

				--
				Assinador Digital UTFPR (mensagem automática, não responda)"""
				.formatted(solicitacao.getSolicitanteNome(), tituloExibido(solicitacao));

		solicitacao.getSignatarios().stream()
				.filter(signatario -> !signatario.assinou())
				.forEach(signatario -> enviar(signatario.getEmail(), assunto, corpo));
	}

	private void enviar(String destinatario, String assunto, String corpo) {
		if (!StringUtils.hasText(destinatario)) {
			log.warn("Notificação não enviada: destinatário sem e-mail. Assunto: {}", assunto);
			return;
		}

		JavaMailSender remetente = propriedades.isEmailHabilitado() ? mailSender.getIfAvailable() : null;
		if (remetente == null) {
			log.info("[E-MAIL SIMULADO] Para: {} | Assunto: {}\n{}", destinatario, assunto, corpo);
			return;
		}

		try {
			SimpleMailMessage mensagem = new SimpleMailMessage();
			mensagem.setFrom(propriedades.getRemetente());
			mensagem.setTo(destinatario);
			mensagem.setSubject(assunto);
			mensagem.setText(corpo);
			remetente.send(mensagem);
			log.info("Notificação enviada por e-mail para {}", destinatario);
		} catch (RuntimeException e) {
			log.error("Não foi possível enviar o e-mail para {}: {}", destinatario, e.getMessage());
		}
	}

	private static String tituloExibido(SolicitacaoAssinatura solicitacao) {
		return StringUtils.hasText(solicitacao.getTitulo()) ? solicitacao.getTitulo() : solicitacao.getNomeArquivo();
	}

	private static String recado(SolicitacaoAssinatura solicitacao) {
		return StringUtils.hasText(solicitacao.getMensagem())
				? "%n%nRecado do solicitante: %s".formatted(solicitacao.getMensagem())
				: "";
	}

	private static String primeiroNome(String nome) {
		if (!StringUtils.hasText(nome)) {
			return "você";
		}
		return nome.trim().split("\\s+")[0];
	}
}
