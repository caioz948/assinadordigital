package br.edu.utfpr.td.tsi.assinadordigital.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Configuração do armazenamento temporário dos PDFs que aguardam assinaturas.
 *
 * <p>
 * Enquanto uma solicitação de assinatura não é concluída (ou cancelada), o PDF
 * fica guardado em disco, fora do classpath da aplicação. Cada solicitação
 * ocupa uma pasta própria, removida assim que o documento é finalizado,
 * cancelado ou expira.
 * </p>
 */
@Component
@ConfigurationProperties(prefix = "assinatura.armazenamento")
public class ArmazenamentoProperties {

	/** Pasta raiz onde as solicitações pendentes são mantidas. */
	private String diretorio = System.getProperty("java.io.tmpdir") + "/assinador-digital/solicitacoes";

	/** Tempo máximo que uma solicitação pode ficar aguardando assinaturas. */
	private Duration validade = Duration.ofDays(30);

	/** Intervalo entre as execuções da rotina de limpeza. */
	private Duration intervaloLimpeza = Duration.ofHours(1);

	/** Tempo que uma solicitação concluída continua disponível para download. */
	private Duration validadeConcluida = Duration.ofDays(7);

	public String getDiretorio() {
		return diretorio;
	}

	public void setDiretorio(String diretorio) {
		this.diretorio = diretorio;
	}

	public Duration getValidade() {
		return validade;
	}

	public void setValidade(Duration validade) {
		this.validade = validade;
	}

	public Duration getIntervaloLimpeza() {
		return intervaloLimpeza;
	}

	public void setIntervaloLimpeza(Duration intervaloLimpeza) {
		this.intervaloLimpeza = intervaloLimpeza;
	}

	public Duration getValidadeConcluida() {
		return validadeConcluida;
	}

	public void setValidadeConcluida(Duration validadeConcluida) {
		this.validadeConcluida = validadeConcluida;
	}
}
