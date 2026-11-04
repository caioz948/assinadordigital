package br.edu.utfpr.td.tsi.assinadordigital.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "assinatura.etiqueta")
public class EtiquetaAssinaturaProperties {

	private String urlValidacao = "http://localhost:8080/validator";

	private String cpfTeste = "123.456.789-09";

	public String getCpfTeste() {
		return cpfTeste;
	}

	public void setCpfTeste(String cpfTeste) {
		this.cpfTeste = cpfTeste;
	}

	public String getUrlValidacao() {
		return urlValidacao;
	}

	public void setUrlValidacao(String urlValidacao) {
		this.urlValidacao = urlValidacao;
	}
}
