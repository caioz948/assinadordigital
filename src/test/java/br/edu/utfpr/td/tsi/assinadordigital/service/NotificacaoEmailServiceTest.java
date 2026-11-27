package br.edu.utfpr.td.tsi.assinadordigital.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import br.edu.utfpr.td.tsi.assinadordigital.config.NotificacaoProperties;
import br.edu.utfpr.td.tsi.assinadordigital.model.Signatario;
import br.edu.utfpr.td.tsi.assinadordigital.model.SolicitacaoAssinatura;
import br.edu.utfpr.td.tsi.assinadordigital.model.StatusSolicitacao;

class NotificacaoEmailServiceTest {

	private NotificacaoProperties propriedades;
	private JavaMailSender mailSender;
	private NotificacaoEmailService servico;

	@BeforeEach
	@SuppressWarnings("unchecked")
	void configurar() {
		propriedades = new NotificacaoProperties();
		propriedades.setUrlBase("http://localhost:8080");
		propriedades.setRemetente("assinador-digital@utfpr.edu.br");

		mailSender = mock(JavaMailSender.class);
		ObjectProvider<JavaMailSender> provedor = mock(ObjectProvider.class);
		when(provedor.getIfAvailable()).thenReturn(mailSender);

		servico = new NotificacaoEmailService(propriedades, provedor);
	}

	@Test
	void naoEnviaEmailQuandoONotificadorEstaDesligado() {
		propriedades.setEmailHabilitado(false);

		servico.notificarConvite(solicitacao(), signatario());

		verify(mailSender, never()).send(org.mockito.ArgumentMatchers.any(SimpleMailMessage.class));
	}

	@Test
	void enviaConviteComLinkDoSistemaEOTituloDoDocumento() {
		propriedades.setEmailHabilitado(true);

		servico.notificarConvite(solicitacao(), signatario());

		ArgumentCaptor<SimpleMailMessage> captura = ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(mailSender).send(captura.capture());

		SimpleMailMessage mensagem = captura.getValue();
		assertThat(mensagem.getTo()).containsExactly("fabioe@utfpr.edu.br");
		assertThat(mensagem.getFrom()).isEqualTo("assinador-digital@utfpr.edu.br");
		assertThat(mensagem.getSubject()).contains("aguardando sua assinatura");
		assertThat(mensagem.getText())
				.contains("Fabio")
				.contains("Ivan Luiz Salvadori")
				.contains("Ata da reunião")
				.contains("http://localhost:8080");
	}

	@Test
	void avisaTodosOsParticipantesQuandoODocumentoEConcluido() {
		propriedades.setEmailHabilitado(true);

		servico.notificarConclusao(solicitacao());

		// Uma mensagem para o solicitante e uma para cada signatário.
		verify(mailSender, org.mockito.Mockito.times(2))
				.send(org.mockito.ArgumentMatchers.any(SimpleMailMessage.class));
	}

	@Test
	void naoEnviaMensagemParaSignatarioSemEmail() {
		propriedades.setEmailHabilitado(true);
		Signatario semEmail = new Signatario("semEmail", "Sem E-mail", "   ", 1);

		servico.notificarConvite(solicitacao(), semEmail);

		verify(mailSender, never()).send(org.mockito.ArgumentMatchers.any(SimpleMailMessage.class));
	}

	private static Signatario signatario() {
		return new Signatario("fabioe", "Fabio Engel de Camargo", "fabioe@utfpr.edu.br", 1);
	}

	private static SolicitacaoAssinatura solicitacao() {
		Instant agora = Instant.now();
		return new SolicitacaoAssinatura("id-1", "ata.pdf", "Ata da reunião de 03/11/2026",
				"Por favor, assinem até sexta.", "ivanlsalvadori", "Ivan Luiz Salvadori",
				"ivanlsalvadori@utfpr.edu.br", agora, agora, StatusSolicitacao.PENDENTE, List.of(signatario()));
	}
}
